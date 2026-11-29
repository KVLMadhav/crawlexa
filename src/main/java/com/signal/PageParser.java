package com.signal;

import static com.signal.Domain.*;

import java.util.*;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

@Component
public class PageParser {
  public static String normalized(String text) {
    return text == null ? "" : text.replaceAll("[\\p{Z}\\s]+", " ").trim();
  }

  public static int length(String text) {
    String s = normalized(text);
    return s.codePointCount(0, s.length());
  }

  public Page parse(SafeFetcher.Result r, int depth, List<String> excluded)
      throws java.io.IOException {
    Document doc = Jsoup.parse(new java.io.ByteArrayInputStream(r.body()), null, r.url());
    var titles = doc.select("title");
    var descriptions =
        doc.select("meta[name]").stream()
            .filter(e -> e.attr("name").equalsIgnoreCase("description"))
            .toList();
    String title = titles.isEmpty() ? "" : normalized(titles.first().text());
    String description =
        descriptions.isEmpty() ? "" : normalized(descriptions.getFirst().attr("content"));
    List<String> canonical = new ArrayList<>();
    for (var e : doc.select("link[href][rel]"))
      if (Arrays.stream(e.attr("rel").split("\\s+")).anyMatch(x -> x.equalsIgnoreCase("canonical")))
        canonical.add(e.attr("abs:href").isBlank() ? e.attr("href") : e.attr("abs:href"));
    var m =
        Pattern.compile("<([^>]+)>\\s*;\\s*rel\\s*=\\s*\"?canonical\"?", Pattern.CASE_INSENSITIVE)
            .matcher(r.header("link"));
    while (m.find()) {
      String target = Urls.resolve(r.url(), m.group(1));
      canonical.add(target == null ? m.group(1) : target);
    }
    List<String> directives = new ArrayList<>();
    for (var e : doc.select("meta[name]"))
      if (Set.of("robots", "googlebot", "signalaudit")
          .contains(e.attr("name").toLowerCase(Locale.ROOT)))
        directives.add(
            e.attr("name").toLowerCase(Locale.ROOT)
                + ":"
                + e.attr("content").toLowerCase(Locale.ROOT));
    for (String header : r.headers().getOrDefault("x-robots-tag", List.of()))
      directives.add("x-robots-tag:" + header.toLowerCase(Locale.ROOT));
    List<Map<String, Object>> images = new ArrayList<>();
    for (var e : doc.select("img")) {
      if (images.size() >= 300) break;
      images.add(
          Map.of(
              "src",
              e.attr("abs:src"),
              "hasAlt",
              e.hasAttr("alt"),
              "alt",
              normalized(e.attr("alt"))));
    }
    Set<String> links = new LinkedHashSet<>();
    for (var e : doc.select("a[href],area[href]")) {
      if (links.size() >= 2000) break;
      String link = Urls.resolve(doc.baseUri(), e.attr("abs:href"));
      if (link != null) links.add(link);
    }
    boolean omit = excluded.stream().anyMatch(java.net.URI.create(r.url()).getPath()::startsWith);
    return new Page(
        r.url(),
        depth,
        title,
        length(title),
        titles.size(),
        description,
        length(description),
        descriptions.size(),
        doc.select("h1").stream().map(e -> normalized(e.text())).toList(),
        images,
        List.copyOf(canonical),
        directives,
        omit,
        List.copyOf(links));
  }

  public static boolean noindex(Page p) {
    return restrictedFor(p, "*");
  }

  public static boolean restrictedFor(Page page, String agent) {
    Pattern restriction = Pattern.compile("(?:^|[\\s,])(?:noindex|none)(?:$|[\\s,])");
    for (String directive : page.directives()) {
      int colon = directive.indexOf(':');
      String name = directive.substring(0, colon), value = directive.substring(colon + 1);
      if (name.equals("robots") || name.equalsIgnoreCase(agent)) {
        if (restriction.matcher(value).find()) return true;
      } else if (name.equals("x-robots-tag")) {
        String scope = "*";
        for (String field : value.split(",")) {
          int separator = field.indexOf(':');
          if (separator >= 0) {
            scope = field.substring(0, separator).trim();
            field = field.substring(separator + 1);
          }
          if ((scope.equals("*") || scope.equalsIgnoreCase(agent))
              && restriction.matcher(field.trim()).find()) return true;
        }
      }
    }
    return false;
  }
}
