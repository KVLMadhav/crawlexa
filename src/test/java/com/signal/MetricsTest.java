package com.signal;

import static com.signal.Domain.*;
import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;

class MetricsTest {
  final Scoring scoring = new Scoring();

  Check check(int group, State state) {
    return new Check(UUID.randomUUID().toString(), group, state, "LOW", "fixture", "", Map.of());
  }

  @Test
  void independentlyCalculatedEqualGroupArithmetic() {
    var groups =
        scoring.metrics(
            List.of(
                check(1, State.PASS),
                check(1, State.FAIL),
                check(2, State.PASS),
                check(3, State.FAIL),
                check(4, State.NA),
                check(5, State.UNKNOWN)));
    var score = scoring.score(groups, 5, false);
    assertThat(score.value()).isEqualTo(50.0);
    assertThat(score.measuredGroups()).isEqualTo(3);
    assertThat(score.eligibleGroups()).isEqualTo(4);
    assertThat(score.completeness()).isEqualTo(.75);
    assertThat(score.provisional()).isTrue();
  }

  @Test
  void keepsZeroAndNoMeasurementsDistinct() {
    assertThat(scoring.score(scoring.metrics(List.of(check(1, State.FAIL))), 1, false).value())
        .isZero();
    assertThat(scoring.score(scoring.metrics(List.of(check(1, State.UNKNOWN))), 1, false).value())
        .isNull();
  }

  @Test
  void partialPerfectSampleIsAlwaysProvisional() {
    assertThat(scoring.score(scoring.metrics(List.of(check(1, State.PASS))), 1, true).provisional())
        .isTrue();
  }

  @Test
  void advisoryDoesNotReduceMeasuredScore() {
    assertThat(
            scoring
                .metrics(List.of(check(1, State.PASS), check(1, State.ADVISORY)))
                .getFirst()
                .score())
        .isEqualTo(100.0);
  }

  @Test
  void canonicalCycleIsDetected() throws Exception {
    Page a = Fixtures.page("<link rel='canonical' href='/b'>");
    Page b =
        new PageParser()
            .parse(
                Fixtures.result(
                    Fixtures.URL + "b", 200, "<link rel='canonical' href='/'>", Map.of()),
                0,
                List.of());
    assertThat(Metrics.hasCycle(a, List.of(a, b))).isTrue();
    assertThat(
            Fixtures.report(List.of(a, b), List.of()).checks().stream().filter(c -> c.group() == 4))
        .allMatch(c -> c.status() == State.FAIL);
  }

  @Test
  void canonicalToBrokenTargetFails() throws Exception {
    Page a = Fixtures.page("<link rel='canonical' href='/gone'>");
    Link broken =
        new Link(
            Fixtures.URL + "gone",
            Fixtures.URL + "gone",
            410,
            "HTTP_ERROR",
            List.of(),
            Set.of(Fixtures.URL),
            Instant.now(),
            "text/html");
    assertThat(
            Fixtures.report(List.of(a), List.of(broken)).checks().stream()
                .filter(c -> c.group() == 4))
        .allMatch(c -> c.status() == State.FAIL);
  }

  @Test
  void noImagesAreNaNotAutomaticPass() throws Exception {
    assertThat(
            Fixtures.report(List.of(Fixtures.page("<h1>Title</h1>")), List.of())
                .metrics()
                .get(6)
                .score())
        .isNull();
  }

  @Test
  void unknownNetworkOutcomeDoesNotBecomeWorking() {
    Link l =
        new Link(
            Fixtures.URL, Fixtures.URL, null, "TIMEOUT", List.of(), Set.of(), Instant.now(), "");
    assertThat(Fixtures.report(List.of(), List.of(l)).checks().stream().filter(c -> c.group() == 2))
        .allMatch(c -> c.status() == State.UNKNOWN);
  }

  @Test
  void zeroSitemapDenominatorIsNa() {
    var report = Fixtures.report(List.of(), List.of());
    assertThat(
            report.checks().stream()
                .filter(c -> c.message().startsWith("Sampled coverage"))
                .findFirst()
                .orElseThrow()
                .status())
        .isEqualTo(State.NA);
  }

  @Test
  void csvBlocksSpreadsheetFormulas() {
    assertThat(Api.cell("  =HYPERLINK(\"x\")")).startsWith("\"'");
    assertThat(Api.cell("safe,quoted")).isEqualTo("\"safe,quoted\"");
    assertThat(Api.cell("@sum")).startsWith("\"'");
  }
}
