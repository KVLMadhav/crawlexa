package com.signal;

import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class Api {
  private final Audits audits;

  public Api(Audits audits) {
    this.audits = audits;
  }

  @GetMapping("/openapi.yaml")
  ResponseEntity<org.springframework.core.io.Resource> openapi() {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("application/yaml"))
        .body(new org.springframework.core.io.ClassPathResource("openapi.yaml"));
  }

  @PostMapping("/audits")
  ResponseEntity<?> create(
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody Audits.Create input,
      Principal user) {
    var view = audits.create(user.getName(), key, input);
    return ResponseEntity.accepted()
        .header("Location", "/api/v1/audits/" + view.id())
        .body(Map.of("id", view.id(), "statusUrl", "/api/v1/audits/" + view.id()));
  }

  @GetMapping("/audits/{id}")
  Audits.View view(@PathVariable UUID id, Principal user) {
    return audits.view(user.getName(), id);
  }

  @GetMapping("/audits")
  List<Audits.Summary> history(@RequestParam(defaultValue = "0") int page, Principal user) {
    return audits.history(user.getName(), page);
  }

  @PostMapping("/audits/{id}/cancel")
  Map<String, String> cancel(@PathVariable UUID id, Principal user) {
    audits.cancel(user.getName(), id);
    return Map.of("status", "CANCELLED");
  }

  @PostMapping("/audits/{id}/recommendations")
  ResponseEntity<?> recommend(@PathVariable UUID id, Principal user) {
    audits.recommend(user.getName(), id);
    return ResponseEntity.accepted().body(Map.of("status", "QUEUED"));
  }

  @DeleteMapping("/audits/{id}")
  ResponseEntity<?> delete(@PathVariable UUID id, Principal user) {
    audits.delete(user.getName(), id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/audits/{id}/export")
  ResponseEntity<?> export(
      @PathVariable UUID id, @RequestParam(defaultValue = "json") String format, Principal user) {
    if (!Set.of("json", "csv").contains(format))
      throw Failure.invalid("Choose json or csv export.");
    var view = audits.view(user.getName(), id);
    var headers = new HttpHeaders();
    headers.setContentDisposition(
        ContentDisposition.attachment().filename("crawlexa-" + id + "." + format).build());
    headers.setCacheControl("no-store");
    if (format.equals("json"))
      return ResponseEntity.ok()
          .headers(headers)
          .contentType(MediaType.APPLICATION_JSON)
          .body(view);
    if (!format.equals("csv")) throw Failure.invalid("Choose json or csv export.");
    StringBuilder csv =
        new StringBuilder("finding_id,metric,status,severity,url,message,evidence\r\n");
    if (view.report() != null)
      for (var check : view.report().checks())
        csv.append(
                String.join(
                    ",",
                    List.of(
                        cell(check.id()),
                        cell(Integer.toString(check.group())),
                        cell(check.status().name()),
                        cell(check.severity()),
                        cell(check.url()),
                        cell(check.message()),
                        cell(audits.json.write(check.evidence())))))
            .append("\r\n");
    return ResponseEntity.ok()
        .headers(headers)
        .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
        .body(csv.toString());
  }

  public static String cell(String value) {
    String text = value == null ? "" : value;
    if (text.stripLeading().matches("(?s)^[=+@\\-\\t\\r\\n].*")) text = "'" + text;
    return "\"" + text.replace("\"", "\"\"") + "\"";
  }
}
