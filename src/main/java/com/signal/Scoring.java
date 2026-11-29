package com.signal;

import static com.signal.Domain.*;

import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class Scoring {
  public static final String VERSION = "equal-groups-1.0";
  public static final List<String> NAMES =
      List.of(
          "Titles & descriptions",
          "Broken internal links",
          "Crawl access & indexing",
          "Canonical consistency",
          "Measured page performance",
          "Main headings",
          "Image alternative text",
          "Sitemap health & coverage");

  public List<Metric> metrics(List<Check> checks) {
    List<Metric> results = new ArrayList<>();
    for (int i = 1; i <= 8; i++) {
      final int group = i;
      List<Check> items = checks.stream().filter(c -> c.group() == group).toList();
      int pass = count(items, State.PASS),
          fail = count(items, State.FAIL),
          unknown = count(items, State.UNKNOWN),
          advisory = count(items, State.ADVISORY),
          na = count(items, State.NA);
      Double score = pass + fail == 0 ? null : 100.0 * pass / (pass + fail);
      results.add(new Metric(i, NAMES.get(i - 1), score, pass, fail, unknown, advisory, na));
    }
    return results;
  }

  private int count(List<Check> checks, State state) {
    return (int) checks.stream().filter(c -> c.status() == state).count();
  }

  public Score score(List<Metric> metrics, int max, boolean partial) {
    List<Metric> eligible =
        metrics.stream()
            .filter(
                m ->
                    m.group() <= max
                        && !(m.na() > 0 && m.pass() + m.fail() + m.unknown() + m.advisory() == 0))
            .toList();
    List<Metric> measured = eligible.stream().filter(m -> m.score() != null).toList();
    Double score =
        measured.isEmpty()
            ? null
            : measured.stream().mapToDouble(Metric::score).average().orElseThrow();
    int known = eligible.stream().mapToInt(m -> m.pass() + m.fail()).sum(),
        unknown = eligible.stream().mapToInt(Metric::unknown).sum();
    double coverage =
        eligible.isEmpty()
            ? 0
            : Math.min(
                (double) measured.size() / eligible.size(),
                known + unknown == 0 ? 0 : (double) known / (known + unknown));
    return new Score(
        score, measured.size(), eligible.size(), coverage, partial || coverage < 1, VERSION);
  }
}
