package com.signal;

import static com.signal.Domain.*;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class Audits {
  public record Create(String url, List<String> exclusions) {}

  public record View(
      UUID id,
      String url,
      String status,
      String stage,
      String aiStatus,
      Instant createdAt,
      Instant updatedAt,
      String errorCode,
      Report report,
      Advice advice) {}

  public record Summary(
      UUID id,
      String url,
      String status,
      String stage,
      String aiStatus,
      Instant createdAt,
      Score extended) {}

  public record Job(
      UUID id,
      UUID auditId,
      String kind,
      UUID leaseId,
      String url,
      List<String> exclusions,
      Checkpoint checkpoint) {}

  final JdbcTemplate db;
  final TransactionTemplate tx;
  final Json json;

  public Audits(JdbcTemplate db, TransactionTemplate tx, Json json) {
    this.db = db;
    this.tx = tx;
    this.json = json;
  }

  UUID user(String email) {
    return db.queryForObject("select id from signal_users where email=?", UUID.class, email);
  }

  public View create(String email, String key, Create input) {
    if (key == null || !key.matches("[A-Za-z0-9_-]{8,100}"))
      throw Failure.invalid(
          "Provide an Idempotency-Key containing 8–100 letters, digits, underscores or hyphens.");
    String url = Urls.publicUri(input.url()).toASCIIString();
    // Reject obvious private/literal addresses before creating a durable job. DNS checked again by
    // the connection resolver.
    String host = java.net.URI.create(url).getHost();
    if (host.equalsIgnoreCase("localhost") || host.contains(":") || host.matches("[0-9.]+"))
      try {
        Urls.checkDns(host);
      } catch (java.net.UnknownHostException e) {
        throw Failure.invalid("The hostname could not be resolved.");
      }
    List<String> exclusions =
        input.exclusions() == null
            ? List.of()
            : input.exclusions().stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .sorted()
                .toList();
    if (exclusions.size() > 20
        || exclusions.stream()
            .anyMatch(s -> !s.startsWith("/") || s.length() > 200 || s.contains("..")))
      throw Failure.invalid("Use up to 20 absolute path prefixes for exclusions.");
    UUID owner = user(email);
    String hash = Json.hash(json.write(new Create(url, exclusions)));
    UUID id =
        tx.execute(
            s -> {
              db.execute("select pg_advisory_xact_lock(71001)");
              var old =
                  db.queryForList(
                      "select id,request_hash from audits where owner_id=? and idempotency_key=?",
                      owner,
                      key);
              if (!old.isEmpty()) {
                if (!hash.equals(old.getFirst().get("request_hash")))
                  throw new Failure(
                      "IDEMPOTENCY_CONFLICT",
                      "This submission key was already used for a different request.",
                      409,
                      false);
                return (UUID) old.getFirst().get("id");
              }
              if (db.queryForObject(
                      "select count(*) from audit_jobs where state='QUEUED'", Long.class)
                  >= 20)
                throw new Failure(
                    "QUEUE_FULL", "The queue is full. Try again in a minute.", 429, true);
              if (db.queryForObject(
                      "select count(*) from audits where owner_id=? and created_at>now()-interval '1 minute'",
                      Long.class,
                      owner)
                  >= 4)
                throw new Failure(
                    "SUBMISSION_LIMIT",
                    "Please wait a minute before starting another audit.",
                    429,
                    true);
              UUID fresh = UUID.randomUUID();
              db.update(
                  "insert into audits(id,owner_id,url,exclusions,idempotency_key,request_hash) values(?,?,?,?::jsonb,?,?)",
                  fresh,
                  owner,
                  url,
                  json.write(exclusions),
                  key,
                  hash);
              db.update(
                  "insert into audit_jobs(id,audit_id,kind) values(?,?,'MEASURE')",
                  UUID.randomUUID(),
                  fresh);
              return fresh;
            });
    return view(email, id);
  }

  public View view(String email, UUID id) {
    var items =
        db.query(
            "select a.* from audits a join signal_users u on u.id=a.owner_id where a.id=? and u.email=?",
            this::mapView,
            id,
            email);
    if (items.isEmpty())
      throw new Failure("AUDIT_NOT_FOUND", "This audit was not found in your account.", 404, false);
    return items.getFirst();
  }

  public List<Summary> history(String email, int page) {
    return db.query(
        "select a.id,a.url,a.status,a.stage,a.ai_status,a.created_at,(a.report->'extended')::text as extended from audits a join signal_users u on u.id=a.owner_id where u.email=? order by a.created_at desc limit 20 offset ?",
        (r, n) ->
            new Summary(
                r.getObject("id", UUID.class),
                r.getString("url"),
                r.getString("status"),
                r.getString("stage"),
                r.getString("ai_status"),
                r.getTimestamp("created_at").toInstant(),
                r.getString("extended") == null
                    ? null
                    : json.read(r.getString("extended"), Score.class)),
        email,
        Math.clamp(page, 0, 10000) * 20);
  }

  private View mapView(java.sql.ResultSet r, int row) throws java.sql.SQLException {
    return new View(
        r.getObject("id", UUID.class),
        r.getString("url"),
        r.getString("status"),
        r.getString("stage"),
        r.getString("ai_status"),
        r.getTimestamp("created_at").toInstant(),
        r.getTimestamp("updated_at").toInstant(),
        r.getString("error_code"),
        r.getString("report") == null ? null : json.read(r.getString("report"), Report.class),
        r.getString("advice") == null ? null : json.read(r.getString("advice"), Advice.class));
  }

  public void cancel(String email, UUID id) {
    view(email, id);
    tx.executeWithoutResult(
        s -> {
          db.update(
              "update audits set status='CANCELLED',stage='Cancelled; available evidence retained',updated_at=now() where id=? and status in ('QUEUED','RUNNING')",
              id);
          db.update(
              "update audit_jobs set state='CANCELLED',lease_id=null where audit_id=? and state in ('QUEUED','RUNNING')",
              id);
          db.update(
              "update audits set ai_status='UNCERTAIN' where id=? and ai_status='RUNNING'", id);
        });
  }

  public void recommend(String email, UUID id) {
    View v = view(email, id);
    if (v.report() == null || Set.of("QUEUED", "RUNNING").contains(v.status()))
      throw new Failure(
          "MEASUREMENT_PENDING", "Wait for measurements before requesting advice.", 409, false);
    if (v.aiStatus().equals("UNCERTAIN"))
      throw new Failure(
          "UNCERTAIN_PROVIDER_RESULT",
          "A previous request may have consumed quota. Review reservations before retrying.",
          409,
          false);
    tx.executeWithoutResult(
        s -> {
          db.execute("select pg_advisory_xact_lock(71001)");
          if (db.queryForObject("select count(*) from audit_jobs where state='QUEUED'", Long.class)
              >= 20)
            throw new Failure("QUEUE_FULL", "The recommendation queue is full.", 429, true);
          int changed =
              db.update(
                  "insert into audit_jobs(id,audit_id,kind) values(?,?,'RECOMMEND') on conflict(audit_id,kind) do update set state='QUEUED',lease_id=null,lease_until=null where audit_jobs.state not in ('QUEUED','RUNNING')",
                  UUID.randomUUID(),
                  id);
          if (changed > 0)
            db.update("update audits set ai_status='QUEUED',updated_at=now() where id=?", id);
        });
  }

  public Job claim() {
    return tx.execute(
        s -> {
          db.execute("select pg_advisory_xact_lock(71002)");
          db.update(
              "update audits set ai_status='UNCERTAIN' where id in (select audit_id from audit_jobs where kind='RECOMMEND' and state='RUNNING' and lease_until<now())");
          db.update(
              "update ai_reservations set state='UNCERTAIN' where state='RESERVED' and created_at<now()-interval '3 minutes'");
          db.update(
              "update audit_jobs set state=case when kind='MEASURE' then 'QUEUED' else 'UNCERTAIN' end,lease_id=null where state='RUNNING' and lease_until<now()");
          long
              measure =
                  db.queryForObject(
                      "select count(*) from audit_jobs where state='RUNNING' and kind='MEASURE'",
                      Long.class),
              ai =
                  db.queryForObject(
                      "select count(*) from audit_jobs where state='RUNNING' and kind='RECOMMEND'",
                      Long.class);
          var candidates =
              db.queryForList(
                  "select j.id,j.audit_id,j.kind,a.url,a.exclusions,a.checkpoint from audit_jobs j join audits a on a.id=j.audit_id where j.state='QUEUED' and ((j.kind='MEASURE' and ?<2) or (j.kind='RECOMMEND' and ?<1)) order by j.created_at for update of j skip locked limit 1",
                  measure,
                  ai);
          if (candidates.isEmpty()) return null;
          var r = candidates.getFirst();
          UUID lease = UUID.randomUUID();
          db.update(
              "update audit_jobs set state='RUNNING',lease_id=?,lease_until=now()+interval '90 seconds',heartbeat=now(),attempts=attempts+1 where id=?",
              lease,
              r.get("id"));
          String kind = r.get("kind").toString();
          db.update(
              kind.equals("MEASURE")
                  ? "update audits set status='RUNNING',stage='Reading crawl access rules',updated_at=now() where id=?"
                  : "update audits set ai_status='RUNNING',updated_at=now() where id=?",
              r.get("audit_id"));
          String[] exclusions = json.read(r.get("exclusions").toString(), String[].class);
          return new Job(
              (UUID) r.get("id"),
              (UUID) r.get("audit_id"),
              kind,
              lease,
              r.get("url").toString(),
              List.of(exclusions),
              json.read(r.get("checkpoint").toString(), Checkpoint.class));
        });
  }

  public boolean heartbeat(Job job) {
    return db.update(
            "update audit_jobs set lease_until=now()+interval '90 seconds',heartbeat=now() where id=? and lease_id=? and state='RUNNING' and lease_until>now()",
            job.id(),
            job.leaseId())
        == 1;
  }

  public void checkpoint(Job job, Checkpoint checkpoint, Report report, String stage) {
    tx.executeWithoutResult(
        s -> {
          if (!heartbeat(job)) throw Failure.stopped();
          db.update(
              "update audits set checkpoint=?::jsonb,report=?::jsonb,stage=?,updated_at=now() where id=?",
              json.write(checkpoint),
              report == null ? null : json.write(report),
              stage,
              job.auditId());
        });
  }

  public void finish(Job job, String state, Report report, String error) {
    tx.executeWithoutResult(
        s -> {
          int changed =
              db.update(
                  "update audit_jobs set state=?,lease_until=null where id=? and lease_id=? and state='RUNNING' and lease_until>now()",
                  state.equals("FAILED") ? "FAILED" : "DONE",
                  job.id(),
                  job.leaseId());
          if (changed != 1) throw Failure.stopped();
          db.update(
              "update audits set status=?,stage=?,report=coalesce(?::jsonb,report),error_code=?,updated_at=now() where id=?",
              state,
              state.equals("FAILED")
                  ? "Audit stopped; inspect available evidence"
                  : "Measurements saved",
              report == null ? null : json.write(report),
              error,
              job.auditId());
        });
  }

  public void finishAdvice(Job job, String status, Advice advice) {
    tx.executeWithoutResult(
        s -> {
          int n =
              db.update(
                  "update audit_jobs set state=?,lease_until=null where id=? and lease_id=? and state='RUNNING' and lease_until>now()",
                  status.equals("READY") || status.equals("CACHED")
                      ? "DONE"
                      : status.equals("UNCERTAIN") ? "UNCERTAIN" : "FAILED",
                  job.id(),
                  job.leaseId());
          if (n != 1) throw Failure.stopped();
          db.update(
              "update audits set ai_status=?,advice=?::jsonb,updated_at=now() where id=?",
              status,
              advice == null ? null : json.write(advice),
              job.auditId());
        });
  }

  public Report storedReport(UUID id) {
    return json.read(
        db.queryForObject("select report::text from audits where id=?", String.class, id),
        Report.class);
  }

  public void beforeFetch(Job job, String origin) {
    if (Thread.currentThread().isInterrupted() || !heartbeat(job)) throw Failure.stopped();
    Long delay =
        tx.execute(
            s -> {
              db.update(
                  "insert into origin_budget(origin,next_request_at) values(?,now()) on conflict do nothing",
                  origin);
              Instant next =
                  db.queryForObject(
                      "select next_request_at from origin_budget where origin=? for update",
                      (r, n) -> r.getTimestamp(1).toInstant(),
                      origin);
              long wait = Math.max(0, Duration.between(Instant.now(), next).toMillis());
              if (wait > 30000)
                throw new Failure("ORIGIN_COOLDOWN", "The origin requested a pause.", 429, true);
              db.update(
                  "update origin_budget set next_request_at=greatest(next_request_at,now())+interval '600 milliseconds' where origin=?",
                  origin);
              return wait;
            });
    try {
      if (delay != null && delay > 0) Thread.sleep(delay);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw Failure.stopped();
    }
  }

  public void cooldown(String origin, int seconds) {
    db.update(
        "insert into origin_budget(origin,next_request_at) values(?,now()+make_interval(secs=>?)) on conflict(origin) do update set next_request_at=greatest(origin_budget.next_request_at,excluded.next_request_at)",
        origin,
        Math.clamp(seconds, 1, 60));
  }

  public void delete(String email, UUID id) {
    view(email, id);
    tx.executeWithoutResult(
        s -> {
          db.update("update audit_jobs set state='CANCELLED',lease_id=null where audit_id=?", id);
          db.update("delete from audits where id=?", id);
        });
  }
}
