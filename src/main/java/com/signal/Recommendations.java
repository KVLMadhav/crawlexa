package com.signal;

import static com.signal.Domain.*;

import jakarta.validation.Validator;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class Recommendations {
  private final Audits audits;
  private final GeminiProvider provider;
  private final Settings settings;
  private final Json json;
  private final Validator validator;

  public Recommendations(
      Audits audits, GeminiProvider provider, Settings settings, Json json, Validator validator) {
    this.audits = audits;
    this.provider = provider;
    this.settings = settings;
    this.json = json;
    this.validator = validator;
  }

  record Evidence(String payload, String hash, Set<String> ids) {}

  Evidence evidence(Report report) {
    // Send code-authored descriptions and opaque IDs. No page HTML, user excerpts, URLs, logs or
    // secrets.
    List<Check> findings =
        report.checks().stream()
            .filter(c -> c.status() == State.FAIL)
            .sorted(Comparator.comparingInt(c -> c.severity().equals("HIGH") ? 0 : 1))
            .toList();
    Map<Integer, List<Check>> groups = new LinkedHashMap<>();
    for (Check c : findings) groups.computeIfAbsent(c.group(), k -> new ArrayList<>()).add(c);
    List<Map<String, Object>> summary = new ArrayList<>();
    Set<String> ids = new HashSet<>();
    for (var entry : groups.entrySet()) {
      if (summary.size() >= 5) break;
      List<Check> sample = entry.getValue().stream().limit(1).toList();
      sample.forEach(c -> ids.add(c.id()));
      summary.add(
          Map.of(
              "group",
              Scoring.NAMES.get(entry.getKey() - 1),
              "count",
              entry.getValue().size(),
              "findings",
              sample.stream()
                  .map(c -> Map.of("id", c.id(), "severity", c.severity(), "check", c.message()))
                  .toList()));
    }
    String payload =
        json.write(
            Map.of(
                "findings",
                summary,
                "provisional",
                report.extended().provisional(),
                "coverage",
                report.extended().completeness(),
                "metricVersion",
                report.metricVersion()));
    return new Evidence(
        payload,
        Json.hash(
            "workspace-1|"
                + payload
                + "|"
                + settings.geminiModel()
                + "|prompt-1|schema-1|"
                + Scoring.VERSION),
        ids);
  }

  public void validate(Advice advice, Set<String> known) {
    if (advice == null || !validator.validate(advice).isEmpty())
      throw new Failure(
          "AI_INVALID_OUTPUT", "The action structure or text lengths were invalid.", 422, false);
    for (Action action : advice.actions()) {
      if (!known.containsAll(action.findingIds())
          || new HashSet<>(action.findingIds()).size() != action.findingIds().size())
        throw new Failure(
            "AI_INVALID_REFERENCES", "An action referred to an unknown finding.", 422, false);
      if ((action.title() + action.why() + action.nextStep())
          .matches("(?s).*(https?://|[0-9]{2,}).*"))
        throw new Failure(
            "AI_UNGROUNDED_TEXT",
            "Action text must refer to stored evidence without inventing URLs or numeric measurements.",
            422,
            false);
    }
    if (known.size() >= 3 && advice.actions().size() < 3)
      throw new Failure(
          "AI_INVALID_OUTPUT",
          "At least three actions are required when there are enough distinct measured groups.",
          422,
          false);
  }

  public void run(Audits.Job job) {
    if (!settings.aiConfigured()) {
      audits.finishAdvice(job, "DISABLED", null);
      return;
    }
    Report report = audits.storedReport(job.auditId());
    Evidence evidence = evidence(report);
    if (evidence.ids().isEmpty()) {
      audits.finishAdvice(job, "NO_MEASURED_ISSUES", null);
      return;
    }
    String cached =
        audits.db.query(
            "select advice::text from advice_cache where cache_key=? and expires_at>now()",
            r -> r.next() ? r.getString(1) : null,
            evidence.hash());
    if (cached != null) {
      Advice advice = json.read(cached, Advice.class);
      validate(advice, evidence.ids());
      audits.finishAdvice(job, "CACHED", advice);
      return;
    }
    // UTF-8 bytes are a conservative upper estimate, not a claim of an exact tokenizer count.
    int estimate =
        (evidence.payload() + GeminiProvider.SYSTEM + provider.schema())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8)
                .length
            + 128;
    if (estimate > settings.llmMaxInputTokens()) {
      audits.finishAdvice(job, "INPUT_BUDGET", null);
      return;
    }
    UUID reservation =
        audits.tx.execute(
            s -> {
              audits.db.execute("select pg_advisory_xact_lock(71003)");
              long minute =
                  audits.db.queryForObject(
                      "select count(*) from ai_reservations where created_at>now()-interval '1 minute'",
                      Long.class);
              long day =
                  audits.db.queryForObject(
                      "select count(*) from ai_reservations where created_at>=date_trunc('day',now() at time zone 'America/Los_Angeles') at time zone 'America/Los_Angeles'",
                      Long.class);
              long input =
                  audits.db.queryForObject(
                      "select coalesce(sum(reserved_input),0) from ai_reservations where created_at>now()-interval '1 minute'",
                      Long.class);
              long tokens =
                  audits.db.queryForObject(
                      "select coalesce(sum(coalesce(actual_total,reserved_total)),0) from ai_reservations where created_at>=date_trunc('day',now() at time zone 'America/Los_Angeles') at time zone 'America/Los_Angeles'",
                      Long.class);
              long cooldown =
                  audits.db.queryForObject(
                      "select count(*) from ai_reservations where state in ('RATE_LIMITED','UNCERTAIN','PROVIDER_FAILED') and created_at>now()-interval '1 minute'",
                      Long.class);
              if (minute >= settings.llmRequestsPerMinute()
                  || day >= settings.llmRequestsPerDay()
                  || input + estimate > settings.llmInputTokensPerMinute()
                  || tokens + estimate + settings.llmMaxOutputTokens()
                      > settings.llmTotalTokensPerDay()
                  || cooldown > 0) return null;
              UUID id = UUID.randomUUID();
              audits.db.update(
                  "insert into ai_reservations(id,audit_id,evidence_hash,model,state,reserved_input,reserved_total) values(?,?,?,?,'RESERVED',?,?)",
                  id,
                  job.auditId(),
                  evidence.hash(),
                  settings.geminiModel(),
                  estimate,
                  estimate + settings.llmMaxOutputTokens());
              return id;
            });
    if (reservation == null) {
      audits.finishAdvice(job, "QUOTA_LIMIT", null);
      return;
    }
    try {
      if (!audits.heartbeat(job)) throw Failure.stopped();
      GeminiProvider.Answer answer = provider.generate(evidence.payload());
      validate(answer.advice(), evidence.ids());
      audits.db.update(
          "update ai_reservations set state='SUCCEEDED',actual_input=?,actual_output=?,actual_total=?,provider_usage=?::jsonb,updated_at=now() where id=?",
          answer.input(),
          answer.output(),
          answer.total(),
          json.write(answer.usage()),
          reservation);
      audits.tx.executeWithoutResult(
          s -> {
            if (!audits.heartbeat(job)) throw Failure.stopped();
            audits.db.update(
                "insert into advice_cache(cache_key,advice,expires_at) values(?,?::jsonb,now()+interval '7 days') on conflict(cache_key) do update set advice=excluded.advice,expires_at=excluded.expires_at",
                evidence.hash(),
                json.write(answer.advice()));
            audits.finishAdvice(job, "READY", answer.advice());
          });
    } catch (Failure e) {
      audits.db.update(
          "update ai_reservations set state='INVALID_OUTPUT',updated_at=now() where id=?",
          reservation);
      if (e.code.equals("LEASE_OR_CANCELLATION")) throw e;
      audits.finishAdvice(job, e.code.equals("AI_DISABLED") ? "DISABLED" : "INVALID_OUTPUT", null);
    } catch (RuntimeException e) {
      Throwable cause = e;
      while (cause.getCause() != null && !(cause instanceof com.google.genai.errors.ApiException))
        cause = cause.getCause();
      String status = "UNCERTAIN";
      if (cause instanceof com.google.genai.errors.ApiException api)
        status =
            switch (api.code()) {
              case 400, 401, 403 -> "INVALID_CREDENTIALS";
              case 404 -> "INVALID_MODEL";
              case 429 -> "RATE_LIMITED";
              case 500, 502, 503, 504 -> "PROVIDER_FAILED";
              default -> "UNCERTAIN";
            };
      // No automatic retries: accepted-but-uncertain calls retain their full reservation.
      audits.db.update(
          "update ai_reservations set state=?,updated_at=now() where id=?", status, reservation);
      audits.finishAdvice(job, status, null);
    }
  }
}
