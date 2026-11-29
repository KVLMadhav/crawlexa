package com.signal;

import static com.signal.Domain.*;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class Crawler {
  private final SafeFetcher fetcher;
  private final PageParser parser;
  private final Sitemaps sitemaps;
  private final Metrics metrics;
  private final Audits audits;
  private final Settings settings;
  private final LabAdapter lab;

  public Crawler(
      SafeFetcher fetcher,
      PageParser parser,
      Sitemaps sitemaps,
      Metrics metrics,
      Audits audits,
      Settings settings,
      LabAdapter lab) {
    this.fetcher = fetcher;
    this.parser = parser;
    this.sitemaps = sitemaps;
    this.metrics = metrics;
    this.audits = audits;
    this.settings = settings;
    this.lab = lab;
  }

  public Report run(Audits.Job job) {
    var state = job.checkpoint();
    String origin = Urls.origin(job.url());
    if (state.startedAt == null) state.startedAt = Instant.now();
    Instant end = state.startedAt.plusSeconds(settings.deadlineSeconds());
    state.configuration =
        Map.of(
            "maxPages",
            settings.maxPages(),
            "maxDepth",
            settings.maxDepth(),
            "maxDestinations",
            settings.maxDestinations(),
            "maxRequests",
            settings.maxRequests(),
            "auditDeadlineSeconds",
            settings.deadlineSeconds(),
            "performanceEnabled",
            settings.performanceEnabled(),
            "userAgent",
            SafeFetcher.USER_AGENT,
            "startedAt",
            state.startedAt.toString());
    Map<String, Robots> access = new HashMap<>();
    java.util.function.Consumer<String> budget =
        url -> {
          if (state.requests >= settings.maxRequests() || Instant.now().isAfter(end)) {
            state.partial = true;
            throw new Failure(
                "NOT_CHECKED_LIMIT", "The request or time budget was reached.", 429, false);
          }
          audits.beforeFetch(job, Urls.origin(url));
          state.requests++;
        };
    java.util.function.Function<String, Robots> robots =
        site ->
            access.computeIfAbsent(
                site, key -> new Robots(fetcher.fetch(key + "/robots.txt", u -> true, budget)));
    Robots primary = robots.apply(origin);
    java.util.function.Predicate<String> allowed =
        url -> robots.apply(Urls.origin(url)).allowed(url, SafeFetcher.USER_AGENT);
    java.util.function.Function<String, SafeFetcher.Result> fetch =
        url -> {
          var result = fetcher.fetch(url, allowed, budget);
          if (result.status() != null && result.status() == 429) {
            int seconds = 30;
            try {
              seconds = Integer.parseInt(result.header("retry-after"));
            } catch (NumberFormatException ignored) {
            }
            audits.cooldown(Urls.origin(url), seconds);
          }
          return result;
        };
    if (state.pages.isEmpty() && state.frontier.isEmpty() && state.attempted.isEmpty())
      state.frontier.add(new CrawlEntry(job.url(), 0));
    while (!state.frontier.isEmpty()
        && state.pages.size() < settings.maxPages()
        && Instant.now().isBefore(end)
        && state.requests < settings.maxRequests()) {
      CrawlEntry next = state.frontier.getFirst();
      if (state.attempted.contains(next.url())) {
        state.frontier.removeFirst();
        continue;
      }
      Link old = state.links.get(next.url());
      // Completed checkpoints are reused. Unparsed queued working HTML may be fetched again to
      // obtain its body.
      if (old != null
          && !old.classification().equals("NOT_CHECKED_LIMIT")
          && !old.classification().equals("WORKING")) {
        state.attempted.add(next.url());
        state.frontier.removeFirst();
        continue;
      }
      var r = fetch.apply(next.url());
      state.links.put(next.url(), link(r, old == null ? Set.of() : old.referringPages()));
      if (r.ok()
          && !r.truncated()
          && r.header("content-type").toLowerCase(Locale.ROOT).contains("text/html")
          && Urls.sameOrigin(origin, r.url())) {
        try {
          Page page = parser.parse(r, next.depth(), job.exclusions());
          if (state.pages.stream().noneMatch(p -> p.url().equals(page.url())))
            state.pages.add(page);
          for (String destination : page.links()) {
            if (!Urls.sameOrigin(origin, destination)) continue;
            Link known = state.links.get(destination);
            if (known == null && state.links.size() >= settings.maxDestinations()) {
              state.partial = true;
              continue;
            }
            Set<String> references =
                new LinkedHashSet<>(known == null ? Set.of() : known.referringPages());
            references.add(page.url());
            state.links.put(
                destination,
                known == null
                    ? new Link(
                        destination,
                        destination,
                        null,
                        "NOT_CHECKED_LIMIT",
                        List.of(),
                        references,
                        null,
                        "")
                    : new Link(
                        known.original(),
                        known.destination(),
                        known.httpStatus(),
                        known.classification(),
                        known.redirects(),
                        references,
                        known.verifiedAt(),
                        known.contentType()));
            if (next.depth() < settings.maxDepth()
                && !state.attempted.contains(destination)
                && state.frontier.stream().noneMatch(p -> p.url().equals(destination)))
              state.frontier.add(new CrawlEntry(destination, next.depth() + 1));
          }
        } catch (java.io.IOException | IllegalArgumentException e) {
          state.partial = true;
        }
      }
      if (r.truncated()) state.partial = true;
      state.attempted.add(next.url());
      state.frontier.removeFirst();
      audits.checkpoint(
          job,
          state,
          metrics.calculate(state, primary, null, List.of()),
          "Crawling · " + state.pages.size() + " HTML pages · " + state.requests + " requests");
    }
    if (!state.frontier.isEmpty()) state.partial = true;
    for (String destination : new ArrayList<>(state.links.keySet())) {
      Link link = state.links.get(destination);
      if (link.verifiedAt() != null) continue;
      if (Instant.now().isAfter(end) || state.requests >= settings.maxRequests()) {
        state.partial = true;
        break;
      }
      var r = fetch.apply(destination);
      state.links.put(destination, link(r, link.referringPages()));
      audits.checkpoint(
          job,
          state,
          metrics.calculate(state, primary, null, List.of()),
          "Verifying internal destinations · " + state.requests + " requests");
    }
    // Verify a bounded set of same-origin declared canonical targets without crawling cross-domain
    // targets.
    for (Page p : state.pages)
      for (String canonical : p.canonicals()) {
        String target = Urls.resolve(p.url(), canonical);
        if (target != null
            && Urls.sameOrigin(origin, target)
            && !state.links.containsKey(target)
            && state.links.size() < settings.maxDestinations()
            && Instant.now().isBefore(end)) {
          var result = fetch.apply(target);
          state.links.put(target, link(result, Set.of(p.url())));
        }
      }
    audits.checkpoint(
        job, state, metrics.calculate(state, primary, null, List.of()), "Inspecting sitemap files");
    Sitemap sitemap = sitemaps.inspect(origin, primary, fetch);
    audits.checkpoint(
        job,
        state,
        metrics.calculate(state, primary, sitemap, List.of()),
        "Measuring the bounded mobile browser sample");
    List<Lab> labs =
        Instant.now().isAfter(end)
            ? List.of()
            : lab.measure(
                state.pages,
                end,
                () -> {
                  if (!audits.heartbeat(job)) throw Failure.stopped();
                });
    return metrics.calculate(state, primary, sitemap, labs);
  }

  private Link link(SafeFetcher.Result r, Set<String> references) {
    return new Link(
        r.original(),
        r.url(),
        r.status(),
        r.classification(),
        r.redirects(),
        references,
        r.timestamp(),
        r.header("content-type"));
  }
}
