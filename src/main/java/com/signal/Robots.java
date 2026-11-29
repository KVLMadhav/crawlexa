package com.signal;

import java.util.*;
import java.util.regex.Pattern;

/** Bounded RFC 9309-style longest-match rules; unknown fetches remain unknown, never allow-all. */
public final class Robots {
  record Rule(String path, boolean allow) {}

  record Group(List<String> agents, List<Rule> rules) {}

  private final List<Group> groups = new ArrayList<>();
  public final List<String> sitemaps = new ArrayList<>();
  public final boolean known;
  public final Integer status;

  public Robots(SafeFetcher.Result result) {
    status = result.status();
    known =
        result.ok() && !result.truncated() || status != null && (status == 404 || status == 410);
    if (!result.ok() || result.truncated()) return;
    List<String> agents = new ArrayList<>();
    List<Rule> rules = new ArrayList<>();
    boolean fields = false;
    String text = new String(result.body(), java.nio.charset.StandardCharsets.UTF_8);
    for (String raw : text.split("\\R")) {
      String line = raw.split("#", 2)[0].trim();
      int colon = line.indexOf(':');
      if (colon < 0) continue;
      String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT),
          value = line.substring(colon + 1).trim();
      if (key.equals("sitemap")) {
        if (sitemaps.size() < 20) sitemaps.add(value);
        continue;
      }
      if (key.equals("user-agent")) {
        if (fields) {
          groups.add(new Group(List.copyOf(agents), List.copyOf(rules)));
          agents.clear();
          rules.clear();
          fields = false;
        }
        agents.add(value.toLowerCase(Locale.ROOT));
      } else if ((key.equals("allow") || key.equals("disallow")) && !agents.isEmpty()) {
        fields = true;
        if (!value.isEmpty()) rules.add(new Rule(value, key.equals("allow")));
      }
    }
    if (!agents.isEmpty()) groups.add(new Group(List.copyOf(agents), List.copyOf(rules)));
  }

  public boolean allowed(String url, String agent) {
    if (!known) return false;
    String path = java.net.URI.create(url).getRawPath();
    String query = java.net.URI.create(url).getRawQuery();
    if (query != null) path += "?" + query;
    String token = agent.toLowerCase(Locale.ROOT);
    int specificity = -1;
    for (Group g : groups)
      for (String a : g.agents)
        if (a.equals("*") || token.contains(a))
          specificity = Math.max(specificity, a.equals("*") ? 0 : a.length());
    int longest = -1;
    boolean allow = true;
    for (Group g : groups) {
      int match =
          g.agents.stream()
              .filter(a -> a.equals("*") || token.contains(a))
              .mapToInt(a -> a.equals("*") ? 0 : a.length())
              .max()
              .orElse(-2);
      if (match != specificity) continue;
      for (Rule rule : g.rules) {
        String p = rule.path;
        boolean end = p.endsWith("$");
        if (end) p = p.substring(0, p.length() - 1);
        String regex =
            "^"
                + Arrays.stream(p.split("\\*", -1))
                    .map(Pattern::quote)
                    .collect(java.util.stream.Collectors.joining(".*"))
                + (end ? "$" : "");
        int length = p.replace("*", "").getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (Pattern.compile(regex).matcher(path).find()
            && (length > longest || length == longest && rule.allow)) {
          longest = length;
          allow = rule.allow;
        }
      }
    }
    return allow;
  }
}
