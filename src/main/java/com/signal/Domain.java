package com.signal;

import java.time.Instant;
import java.util.*;

public final class Domain {
  private Domain() {}

  public enum State {
    PASS,
    FAIL,
    ADVISORY,
    UNKNOWN,
    NA
  }

  public record Check(
      String id,
      int group,
      State status,
      String severity,
      String message,
      String url,
      Map<String, Object> evidence) {}

  public record Metric(
      int group,
      String name,
      Double score,
      int pass,
      int fail,
      int unknown,
      int advisory,
      int na) {}

  public record Score(
      Double value,
      int measuredGroups,
      int eligibleGroups,
      double completeness,
      boolean provisional,
      String version) {}

  public record Page(
      String url,
      int depth,
      String title,
      int titleLength,
      int titleDeclarations,
      String description,
      int descriptionLength,
      int descriptionDeclarations,
      List<String> h1,
      List<Map<String, Object>> images,
      List<String> canonicals,
      List<String> directives,
      boolean excluded,
      List<String> links) {}

  public record Link(
      String original,
      String destination,
      Integer httpStatus,
      String classification,
      List<String> redirects,
      Set<String> referringPages,
      Instant verifiedAt,
      String contentType) {
    public boolean broken() {
      return httpStatus != null && httpStatus >= 400 && httpStatus <= 599;
    }
  }

  public record Lab(
      String url,
      Double lcpMs,
      Double cls,
      int runs,
      String profile,
      String tool,
      Instant timestamp,
      String error,
      Map<String, Object> configuration) {}

  public record Sitemap(
      Set<String> urls, List<Map<String, Object>> files, List<String> problems, boolean complete) {}

  public record Report(
      List<Page> pages,
      List<Link> links,
      List<Check> checks,
      List<Metric> metrics,
      Score core,
      Score extended,
      List<Lab> performance,
      Sitemap sitemap,
      boolean partial,
      int requests,
      List<String> limitations,
      String metricVersion,
      Map<String, Object> configuration) {}

  public record Action(
      @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(3) int priority,
      @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 90)
          String title,
      @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 260)
          String why,
      @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 320)
          String nextStep,
      @jakarta.validation.constraints.NotEmpty @jakarta.validation.constraints.Size(max = 8)
          List<String> findingIds) {}

  public record Advice(
      @jakarta.validation.Valid
          @jakarta.validation.constraints.NotNull
          @jakarta.validation.constraints.Size(min = 1, max = 5)
          List<Action> actions) {}

  public record CrawlEntry(String url, int depth) {}

  public static class Checkpoint {
    public List<Page> pages = new ArrayList<>();
    public Map<String, Link> links = new LinkedHashMap<>();
    public List<CrawlEntry> frontier = new ArrayList<>();
    public Set<String> attempted = new LinkedHashSet<>();
    public int requests;
    public boolean partial;
    public Instant startedAt;
    public Map<String, Object> configuration = new LinkedHashMap<>();
  }
}
