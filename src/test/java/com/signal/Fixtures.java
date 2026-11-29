package com.signal;

import static com.signal.Domain.*;

import com.fasterxml.jackson.databind.json.JsonMapper;
import java.time.Instant;
import java.util.*;

final class Fixtures {
  static final String URL = "https://product.example/";
  static final Json JSON = new Json(JsonMapper.builder().findAndAddModules().build());

  static Settings settings() {
    Settings s = org.mockito.Mockito.mock(Settings.class);
    org.mockito.Mockito.when(s.mode()).thenReturn("development");
    org.mockito.Mockito.when(s.maxPages()).thenReturn(25);
    org.mockito.Mockito.when(s.maxDepth()).thenReturn(3);
    org.mockito.Mockito.when(s.maxDestinations()).thenReturn(150);
    org.mockito.Mockito.when(s.maxRequests()).thenReturn(220);
    org.mockito.Mockito.when(s.fetchSeconds()).thenReturn(2);
    org.mockito.Mockito.when(s.deadlineSeconds()).thenReturn(60);
    org.mockito.Mockito.when(s.geminiModel()).thenReturn("gemini-3.1-flash-lite");
    org.mockito.Mockito.when(s.llmMaxInputTokens()).thenReturn(3000);
    org.mockito.Mockito.when(s.llmMaxOutputTokens()).thenReturn(1000);
    org.mockito.Mockito.when(s.llmRequestsPerMinute()).thenReturn(2);
    org.mockito.Mockito.when(s.llmRequestsPerDay()).thenReturn(20);
    org.mockito.Mockito.when(s.llmInputTokensPerMinute()).thenReturn(8000);
    org.mockito.Mockito.when(s.llmTotalTokensPerDay()).thenReturn(60000);
    return s;
  }

  static SafeFetcher.Result result(
      String url, int code, String html, Map<String, List<String>> headers) {
    return new SafeFetcher.Result(
        url,
        url,
        code,
        code >= 400 ? "HTTP_ERROR" : "WORKING",
        List.of(),
        headers,
        html.getBytes(java.nio.charset.StandardCharsets.UTF_8),
        false,
        Instant.now());
  }

  static SafeFetcher.Result html(String body) {
    return result(URL, 200, body, Map.of("content-type", List.of("text/html; charset=UTF-8")));
  }

  static Page page(String body) throws Exception {
    return new PageParser().parse(html(body), 0, List.of());
  }

  static Robots robots() {
    return new Robots(result(URL + "robots.txt", 200, "User-agent: *\nAllow: /", Map.of()));
  }

  static Report report(List<Page> pages, List<Link> links) {
    Checkpoint c = new Checkpoint();
    c.pages.addAll(pages);
    links.forEach(l -> c.links.put(l.original(), l));
    return new Metrics(new Scoring())
        .calculate(c, robots(), new Sitemap(Set.of(), List.of(), List.of(), true), List.of());
  }
}
