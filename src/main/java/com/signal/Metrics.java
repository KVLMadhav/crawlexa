package com.signal;

import static com.signal.Domain.*;

import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class Metrics {
  private final Scoring scoring;

  public Metrics(Scoring scoring) {
    this.scoring = scoring;
  }

  private void add(
      List<Check> checks,
      int group,
      State state,
      String message,
      String url,
      Map<String, Object> evidence) {
    checks.add(
        new Check(
            "F" + group + "-" + Json.hash(url + message).substring(0, 12),
            group,
            state,
            state == State.FAIL
                ? (group == 2 ? "HIGH" : "MEDIUM")
                : state == State.UNKNOWN ? "UNKNOWN" : "LOW",
            message,
            url,
            evidence));
  }

  public Report calculate(Checkpoint checkpoint, Robots robots, Sitemap sitemap, List<Lab> labs) {
    List<Check> c = new ArrayList<>();
    for (Page p : checkpoint.pages) {
      add(
          c,
          1,
          p.titleDeclarations() == 1 && p.titleLength() >= 30 && p.titleLength() <= 60
              ? State.PASS
              : State.FAIL,
          "Title: one declaration, 30–60 Unicode code points",
          p.url(),
          Map.of(
              "text",
              p.title(),
              "characters",
              p.titleLength(),
              "declarations",
              p.titleDeclarations()));
      add(
          c,
          1,
          p.descriptionDeclarations() == 1
                  && p.descriptionLength() >= 70
                  && p.descriptionLength() <= 160
              ? State.PASS
              : State.FAIL,
          "Description: one declaration, 70–160 Unicode code points",
          p.url(),
          Map.of(
              "text",
              p.description(),
              "characters",
              p.descriptionLength(),
              "declarations",
              p.descriptionDeclarations()));
      add(
          c,
          3,
          p.excluded() ? State.NA : PageParser.noindex(p) ? State.FAIL : State.PASS,
          "Observed indexing directives on an assumed marketing page",
          p.url(),
          Map.of(
              "directives",
              p.directives(),
              "excluded",
              p.excluded(),
              "googlebotAllowed",
              robots.allowed(p.url(), "Googlebot"),
              "signalAllowed",
              robots.allowed(p.url(), SafeFetcher.USER_AGENT)));
      add(
          c,
          3,
          p.excluded()
              ? State.NA
              : PageParser.restrictedFor(p, "googlebot") ? State.FAIL : State.PASS,
          "Observed Googlebot indexing directives (reported separately)",
          p.url(),
          Map.of(
              "directives",
              p.directives(),
              "restrictionObserved",
              PageParser.restrictedFor(p, "googlebot")));
      List<String> resolved = p.canonicals().stream().map(u -> Urls.resolve(p.url(), u)).toList();
      if (p.canonicals().isEmpty())
        add(c, 4, State.ADVISORY, "No canonical declared; review preferred URL", p.url(), Map.of());
      else if (resolved.contains(null) || new HashSet<>(resolved).size() > 1)
        add(
            c,
            4,
            State.FAIL,
            "Malformed or conflicting canonical declarations",
            p.url(),
            Map.of("declared", p.canonicals()));
      else {
        String target = resolved.getFirst();
        Link link = checkpoint.links.get(target);
        boolean self = target.equals(p.url());
        Page targetPage =
            checkpoint.pages.stream().filter(x -> x.url().equals(target)).findFirst().orElse(null);
        boolean cycle = hasCycle(p, checkpoint.pages);
        boolean contradiction =
            PageParser.restrictedFor(p, "googlebot")
                || targetPage != null && PageParser.restrictedFor(targetPage, "googlebot");
        State status =
            cycle || contradiction || link != null && link.broken()
                ? State.FAIL
                : self || targetPage != null ? State.PASS : State.UNKNOWN;
        add(
            c,
            4,
            status,
            "Canonical relationship and inspected target",
            p.url(),
            Map.of(
                "declared",
                p.canonicals(),
                "target",
                target,
                "selfReference",
                self,
                "cycle",
                cycle,
                "contradiction",
                contradiction,
                "targetVerification",
                link == null ? "UNVERIFIED" : link.classification()));
      }
      add(
          c,
          6,
          p.h1().size() == 1 && !p.h1().getFirst().isBlank() ? State.PASS : State.FAIL,
          "One clear nonempty H1 (project convention)",
          p.url(),
          Map.of("headings", p.h1(), "count", p.h1().size()));
      if (p.images().isEmpty())
        add(c, 7, State.NA, "No img elements on this page", p.url(), Map.of());
      else {
        long
            missing =
                p.images().stream().filter(i -> !Boolean.TRUE.equals(i.get("hasAlt"))).count(),
            empty =
                p.images().stream()
                    .filter(
                        i ->
                            Boolean.TRUE.equals(i.get("hasAlt"))
                                && i.get("alt").toString().isEmpty())
                    .count();
        add(
            c,
            7,
            missing == 0 ? State.PASS : State.FAIL,
            "Image alt attributes; empty text may be decorative",
            p.url(),
            Map.of(
                "total",
                p.images().size(),
                "missing",
                missing,
                "empty",
                empty,
                "nonempty",
                p.images().size() - missing - empty,
                "images",
                p.images()));
      }
    }
    if (checkpoint.pages.isEmpty())
      for (int g : List.of(1, 3, 4, 6, 7))
        add(c, g, State.UNKNOWN, "No successfully parsed HTML pages", "", Map.of());
    for (Link link : checkpoint.links.values()) {
      State state =
          link.broken()
              ? State.FAIL
              : link.classification().equals("WORKING") ? State.PASS : State.UNKNOWN;
      Map<String, Object> evidence = new LinkedHashMap<>();
      evidence.put("original", link.original());
      evidence.put("final", link.destination());
      evidence.put("status", link.httpStatus());
      evidence.put("classification", link.classification());
      evidence.put("referringPages", link.referringPages());
      evidence.put("redirectChain", link.redirects());
      evidence.put("verifiedAt", link.verifiedAt());
      add(
          c,
          2,
          state,
          link.broken()
              ? "Confirmed HTTP error; 403 may restrict access and 429 indicates throttling"
              : "Internal destination verification",
          link.original(),
          evidence);
      if (!link.classification().equals("WORKING") && !link.classification().equals("HTTP_ERROR"))
        add(
            c,
            3,
            State.UNKNOWN,
            "Destination accessibility could not be determined",
            link.original(),
            Map.of("classification", link.classification()));
    }
    if (checkpoint.links.isEmpty())
      add(c, 2, State.UNKNOWN, "No internal destinations verified", "", Map.of());
    if (!robots.known)
      add(
          c,
          3,
          State.UNKNOWN,
          "Robots rules could not be determined; crawling was restricted",
          "",
          Map.of());
    if (labs.isEmpty())
      add(
          c,
          5,
          State.UNKNOWN,
          "Isolated browser measurements unavailable or disabled",
          "",
          Map.of("sampling", "Homepage, then up to two inspected product/pricing pages"));
    for (Lab lab : labs) {
      boolean measured = lab.lcpMs() != null && lab.cls() != null && lab.runs() > 0;
      add(
          c,
          5,
          !measured
              ? State.UNKNOWN
              : lab.lcpMs() <= 2500 && lab.cls() <= 0.1 ? State.PASS : State.FAIL,
          "Mobile lab LCP ≤2,500 ms and CLS ≤0.1",
          lab.url(),
          Map.of("measurement", lab));
    }
    if (sitemap == null) add(c, 8, State.UNKNOWN, "Sitemap inspection pending", "", Map.of());
    else {
      long denominator =
          checkpoint.pages.stream().filter(p -> eligible(p, checkpoint.pages)).count();
      long numerator =
          checkpoint.pages.stream()
              .filter(p -> eligible(p, checkpoint.pages) && sitemap.urls().contains(p.url()))
              .count();
      boolean found =
          sitemap.files().stream().anyMatch(f -> f.get("status").toString().startsWith("PARSED"));
      add(
          c,
          8,
          !sitemap.complete()
              ? State.UNKNOWN
              : !sitemap.problems().isEmpty() ? State.FAIL : found ? State.PASS : State.ADVISORY,
          "Bounded sitemap fetch and parse health",
          "",
          Map.of(
              "files",
              sitemap.files(),
              "problems",
              sitemap.problems(),
              "complete",
              sitemap.complete()));
      add(
          c,
          8,
          denominator == 0
              ? State.NA
              : !found
                  ? State.ADVISORY
                  : !sitemap.complete()
                      ? State.UNKNOWN
                      : numerator == denominator ? State.PASS : State.FAIL,
          "Sampled coverage of audited intended-indexable canonical pages",
          "",
          Map.of(
              "numerator",
              numerator,
              "denominator",
              denominator,
              "inspectedSitemapUrls",
              sitemap.urls().size(),
              "scope",
              "Inspected sample only"));
      if (!found)
        add(
            c,
            8,
            State.ADVISORY,
            "No usable sitemap found; this may be reasonable for a small well-linked site",
            "",
            Map.of());
    }
    if (checkpoint.partial)
      for (int g = 1; g <= 8; g++)
        add(
            c,
            g,
            State.UNKNOWN,
            "Coverage limited by crawl, response, request or time budgets",
            "",
            Map.of());
    List<Metric> groups = scoring.metrics(c);
    return new Report(
        List.copyOf(checkpoint.pages),
        List.copyOf(checkpoint.links.values()),
        c,
        groups,
        scoring.score(groups, 5, checkpoint.partial),
        scoring.score(groups, 8, checkpoint.partial),
        labs,
        sitemap,
        checkpoint.partial,
        checkpoint.requests,
        List.of(
            "Static HTML discovery misses links created only by JavaScript.",
            "Exact origin scope; external links are not crawled. Query parameters and path case are preserved.",
            "Assignment character ranges are conventions, not Google ranking requirements.",
            "No restriction observed does not prove search indexing. Intentional exclusions are N/A.",
            "Missing canonicals and sitemaps are advisory. Nonempty alt text does not prove quality.",
            "Browser results cover only listed pages and runs; they are lab snapshots, not field Core Web Vitals or INP.",
            "No comprehensive soft-404 or fragment target detection. No ranking or traffic guarantee.",
            "Responses capped at 2 MiB compressed and decompressed; pages over that limit remain unparsed.",
            "Images limited to 300 and extracted destinations to 2,000 per page; scope limits are disclosed."),
        "metrics-1.0",
        checkpoint.configuration);
  }

  static boolean eligible(Page p, List<Page> pages) {
    if (p.excluded() || PageParser.restrictedFor(p, "googlebot")) return false;
    if (p.canonicals().isEmpty()) return true;
    List<String> resolved = p.canonicals().stream().map(c -> Urls.resolve(p.url(), c)).toList();
    return !resolved.contains(null)
        && new HashSet<>(resolved).size() == 1
        && resolved.getFirst().equals(p.url());
  }

  static boolean hasCycle(Page start, List<Page> pages) {
    Map<String, Page> byUrl = new HashMap<>();
    pages.forEach(p -> byUrl.put(p.url(), p));
    Set<String> seen = new HashSet<>();
    Page current = start;
    while (current != null && current.canonicals().size() == 1) {
      String next = Urls.resolve(current.url(), current.canonicals().getFirst());
      if (next == null || next.equals(current.url())) return false;
      if (!seen.add(current.url())) return true;
      current = byUrl.get(next);
    }
    return false;
  }
}
