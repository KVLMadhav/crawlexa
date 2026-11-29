package com.signal;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class Worker {
  private static final Logger LOG = LoggerFactory.getLogger(Worker.class);
  private final Audits audits;
  private final Crawler crawler;
  private final Recommendations recommendations;
  private final Settings settings;
  private final MeterRegistry meters;
  private final AtomicBoolean running = new AtomicBoolean();
  private volatile Audits.Job active;
  private volatile boolean stopping;

  public Worker(
      Audits audits,
      Crawler crawler,
      Recommendations recommendations,
      Settings settings,
      MeterRegistry meters) {
    this.audits = audits;
    this.crawler = crawler;
    this.recommendations = recommendations;
    this.settings = settings;
    this.meters = meters;
  }

  @Scheduled(fixedDelay = 1200, initialDelay = 2000)
  public void poll() {
    if (stopping || !settings.worker() || !running.compareAndSet(false, true)) return;
    long start = System.nanoTime();
    try {
      active = audits.claim();
      if (active == null) return;
      if (active.kind().equals("MEASURE")) {
        var report = crawler.run(active);
        if (report.pages().isEmpty()) audits.finish(active, "FAILED", report, "NO_HTML_MEASURED");
        else
          audits.finish(
              active,
              report.partial() || report.extended().provisional() ? "PARTIAL" : "COMPLETED",
              report,
              null);
      } else recommendations.run(active);
      meters.counter("signal.jobs.finished", "kind", active.kind()).increment();
    } catch (Failure e) {
      if (active != null && !e.code.equals("LEASE_OR_CANCELLATION")) fail(e.code);
    } catch (org.springframework.dao.DataAccessException e) {
      LOG.error(
          "Worker database operation failed; job={} classification={}",
          active == null ? "none" : active.id(),
          e.getClass().getSimpleName());
    } catch (Exception e) {
      LOG.error(
          "Worker failed; job={} classification={}",
          active == null ? "none" : active.id(),
          e.getClass().getSimpleName());
      if (active != null) fail("INTERNAL_WORKER_FAILURE");
    } finally {
      if (active != null)
        meters
            .timer("signal.job.duration", "kind", active.kind())
            .record(System.nanoTime() - start, java.util.concurrent.TimeUnit.NANOSECONDS);
      active = null;
      running.set(false);
    }
  }

  private void fail(String code) {
    try {
      if (active.kind().equals("MEASURE")) audits.finish(active, "FAILED", null, code);
      else audits.finishAdvice(active, "FAILED", null);
    } catch (Failure | org.springframework.dao.DataAccessException ignored) {
      LOG.warn("Failure persistence deferred to lease recovery; job={}", active.id());
    }
  }

  @Scheduled(fixedDelay = 10000)
  public void heartbeat() {
    Audits.Job job = active;
    if (job != null)
      try {
        audits.heartbeat(job);
      } catch (org.springframework.dao.DataAccessException e) {
        LOG.warn("Worker heartbeat delayed; job={}", job.id());
      }
  }

  @PreDestroy
  void stop() {
    stopping = true;
  }
}
