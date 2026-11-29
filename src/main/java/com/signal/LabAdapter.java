package com.signal;

import static com.signal.Domain.*;

import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class LabAdapter {
  private final Settings settings;
  private final Json json;
  private final JdbcTemplate db;
  private final HttpClient client =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(3))
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();

  public LabAdapter(Settings settings, Json json, JdbcTemplate db) {
    this.settings = settings;
    this.json = json;
    this.db = db;
  }

  public List<Lab> measure(List<Page> pages) {
    return measure(pages, Instant.now().plusSeconds(240), () -> {});
  }

  public List<Lab> measure(List<Page> pages, Instant deadline, Runnable alive) {
    if (!settings.performanceEnabled() || !settings.egressVerified() || pages.isEmpty())
      return List.of();
    List<Page> sample = new ArrayList<>();
    sample.add(pages.getFirst());
    pages.stream()
        .filter(
            p ->
                !p.url().equals(pages.getFirst().url())
                    && URI.create(p.url()).getPath().matches("(?i).*(product|feature|pricing).*"))
        .sorted(Comparator.comparing(Page::url))
        .limit(2)
        .forEach(sample::add);
    List<Lab> labs = new ArrayList<>();
    UUID owner = UUID.randomUUID();
    int acquired =
        db.update(
            "insert into capacity_leases(name,owner_id,expires_at) values('browser',?,now()+interval '90 seconds') on conflict(name) do update set owner_id=excluded.owner_id,expires_at=excluded.expires_at where capacity_leases.expires_at<now()",
            owner);
    if (acquired != 1)
      return List.of(
          new Lab(
              sample.getFirst().url(),
              null,
              null,
              0,
              "Mobile simulated",
              "Lighthouse",
              Instant.now(),
              "Global browser capacity busy; not measured",
              Map.of()));
    try {
      for (Page page : sample) {
        alive.run();
        if (db.update(
                "update capacity_leases set expires_at=now()+interval '90 seconds' where name='browser' and owner_id=? and expires_at>now()",
                owner)
            != 1) throw Failure.stopped();
        if (Duration.between(Instant.now(), deadline).toSeconds() < 80) {
          labs.add(
              new Lab(
                  page.url(),
                  null,
                  null,
                  0,
                  "Mobile simulated",
                  "Lighthouse",
                  Instant.now(),
                  "Insufficient remaining audit deadline for a bounded browser run",
                  Map.of()));
          break;
        }
        try {
          Urls.publicUri(page.url());
          var request =
              HttpRequest.newBuilder(URI.create(settings.performanceUrl() + "/measure"))
                  .timeout(Duration.ofSeconds(80))
                  .header("Content-Type", "application/json")
                  .POST(HttpRequest.BodyPublishers.ofString(json.write(Map.of("url", page.url()))))
                  .build();
          var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
          String raw;
          try (var input = response.body()) {
            byte[] bytes = input.readNBytes(128 * 1024 + 1);
            if (bytes.length > 128 * 1024) throw new java.io.IOException("Lab output limit");
            raw = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
          }
          if (response.statusCode() != 200) throw new java.io.IOException("Lab unavailable");
          @SuppressWarnings("unchecked")
          Map<String, Object> data = json.read(raw, Map.class);
          Double lcp = data.get("lcp_ms") instanceof Number n ? n.doubleValue() : null,
              cls = data.get("cls") instanceof Number n ? n.doubleValue() : null;
          if (lcp != null && (!Double.isFinite(lcp) || lcp < 0)
              || cls != null && (!Double.isFinite(cls) || cls < 0))
            throw new java.io.IOException("Invalid lab measurement");
          labs.add(
              new Lab(
                  page.url(),
                  lcp,
                  cls,
                  ((Number) data.getOrDefault("runs", 0)).intValue(),
                  String.valueOf(data.get("profile")),
                  String.valueOf(data.get("tool")),
                  Instant.parse(data.get("timestamp").toString()),
                  data.get("error") == null ? null : data.get("error").toString(),
                  data));
          alive.run();
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw Failure.stopped();
        } catch (java.io.IOException | IllegalArgumentException e) {
          labs.add(
              new Lab(
                  page.url(),
                  null,
                  null,
                  0,
                  "Mobile simulated",
                  "Lighthouse",
                  Instant.now(),
                  "Isolated browser measurement unavailable",
                  Map.of()));
        }
      }
    } finally {
      db.update("delete from capacity_leases where name='browser' and owner_id=?", owner);
    }
    return labs;
  }
}
