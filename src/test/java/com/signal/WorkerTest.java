package com.signal;

import static org.mockito.Mockito.*;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.*;
import org.junit.jupiter.api.Test;

class WorkerTest {
  @Test
  void noHtmlCannotBeReportedAsSuccessfulCompletion() {
    var audits = mock(Audits.class);
    var crawler = mock(Crawler.class);
    var settings = Fixtures.settings();
    when(settings.worker()).thenReturn(true);
    var job =
        new Audits.Job(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "MEASURE",
            UUID.randomUUID(),
            Fixtures.URL,
            List.of(),
            new Domain.Checkpoint());
    var report = Fixtures.report(List.of(), List.of());
    when(audits.claim()).thenReturn(job);
    when(crawler.run(job)).thenReturn(report);
    new Worker(audits, crawler, mock(Recommendations.class), settings, new SimpleMeterRegistry())
        .poll();
    verify(audits).finish(job, "FAILED", report, "NO_HTML_MEASURED");
  }

  @Test
  void missingBrowserMeasurementKeepsAuditPartial() throws Exception {
    var audits = mock(Audits.class);
    var crawler = mock(Crawler.class);
    var settings = Fixtures.settings();
    when(settings.worker()).thenReturn(true);
    var job =
        new Audits.Job(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "MEASURE",
            UUID.randomUUID(),
            Fixtures.URL,
            List.of(),
            new Domain.Checkpoint());
    var report = Fixtures.report(List.of(Fixtures.page("<title>Product</title>")), List.of());
    when(audits.claim()).thenReturn(job);
    when(crawler.run(job)).thenReturn(report);
    new Worker(audits, crawler, mock(Recommendations.class), settings, new SimpleMeterRegistry())
        .poll();
    verify(audits).finish(job, "PARTIAL", report, null);
  }
}
