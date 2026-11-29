package com.signal;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class Operations {
  private final Audits audits;
  private final Settings settings;

  public Operations(Audits audits, Settings settings, MeterRegistry registry) {
    this.audits = audits;
    this.settings = settings;
    registry.gauge("signal.queue.depth", this, o -> o.count("QUEUED"));
    registry.gauge("signal.jobs.active", this, o -> o.count("RUNNING"));
  }

  double count(String state) {
    try {
      return audits.db.queryForObject(
          "select count(*) from audit_jobs where state=?", Long.class, state);
    } catch (org.springframework.dao.DataAccessException e) {
      return Double.NaN;
    }
  }

  @Scheduled(fixedDelay = 3600000, initialDelay = 60000)
  public void retain() {
    audits.db.update(
        "delete from audits where updated_at<now()-make_interval(days=>?) and status not in ('QUEUED','RUNNING')",
        settings.retentionDays());
    audits.db.update("delete from advice_cache where expires_at<now()");
    audits.db.update("delete from origin_budget where next_request_at<now()-interval '1 day'");
    audits.db.update("delete from login_attempts where window_start<now()-interval '1 day'");
    audits.db.update("delete from ai_reservations where created_at<now()-interval '32 days'");
  }
}
