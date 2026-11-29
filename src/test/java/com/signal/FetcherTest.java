package com.signal;

import static org.assertj.core.api.Assertions.*;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.util.*;
import okhttp3.mockwebserver.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class FetcherTest {
  @Test
  void boundsCompressedAndDecompressedBodies() throws Exception {
    byte[] large = new byte[SafeFetcher.BODY_LIMIT + 100];
    var raw = SafeFetcher.boundedBody(200, Map.of(), new ByteArrayInputStream(large));
    assertThat(raw.truncated()).isTrue();
    assertThat(raw.body()).hasSize(SafeFetcher.BODY_LIMIT);
    var encoded = new ByteArrayOutputStream();
    try (var gzip = new java.util.zip.GZIPOutputStream(encoded)) {
      gzip.write(large);
    }
    var decoded =
        SafeFetcher.boundedBody(
            200,
            Map.of("content-encoding", List.of("gzip")),
            new ByteArrayInputStream(encoded.toByteArray()));
    assertThat(decoded.truncated()).isTrue();
    assertThat(decoded.body()).hasSize(SafeFetcher.BODY_LIMIT);
  }

  @Test
  void supportsGzipSitemapsByMagicBytes() throws Exception {
    var encoded = new ByteArrayOutputStream();
    try (var gzip = new java.util.zip.GZIPOutputStream(encoded)) {
      gzip.write("<urlset><url><loc>https://product.example/</loc></url></urlset>".getBytes());
    }
    var decoded =
        SafeFetcher.boundedBody(200, Map.of(), new ByteArrayInputStream(encoded.toByteArray()));
    assertThat(new Sitemaps().parse(decoded.body()).locations()).containsExactly(Fixtures.URL);
  }

  MockWebServer server;
  SafeFetcher fetcher;

  @BeforeEach
  void open() throws Exception {
    server = new MockWebServer();
    server.start();
    var client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    fetcher =
        new SafeFetcher(
            uri -> {
              try {
                var target =
                    server.url(
                        uri.getRawPath()
                            + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery()));
                var result =
                    client.send(
                        HttpRequest.newBuilder(target.uri()).GET().build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                return new SafeFetcher.Response(
                    result.statusCode(), result.headers().map(), result.body(), false);
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(e);
              }
            });
  }

  @AfterEach
  void close() throws Exception {
    server.close();
  }

  SafeFetcher.Result get(String path) {
    return fetcher.fetch("https://product.example" + path, u -> true, u -> {});
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 403, 404, 410, 429, 500, 503})
  void reportsAuthoritativeGet(int code) throws Exception {
    server.enqueue(new MockResponse().setResponseCode(code));
    var result = get("/page");
    assertThat(result.status()).isEqualTo(code);
    assertThat(result.classification()).isEqualTo(code >= 400 ? "HTTP_ERROR" : "WORKING");
    assertThat(server.takeRequest().getMethod()).isEqualTo("GET");
  }

  @Test
  void headUnsupportedCannotCauseFalseBrokenLink() throws Exception {
    server.setDispatcher(
        new Dispatcher() {
          @Override
          public MockResponse dispatch(RecordedRequest r) {
            return new MockResponse().setResponseCode(r.getMethod().equals("HEAD") ? 405 : 200);
          }
        });
    assertThat(get("/works").classification()).isEqualTo("WORKING");
    assertThat(server.getRequestCount()).isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 404})
  void followsRedirectToRealFinalStatus(int finalCode) {
    server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/final"));
    server.enqueue(new MockResponse().setResponseCode(finalCode));
    var result = get("/old");
    assertThat(result.status()).isEqualTo(finalCode);
    assertThat(result.url()).endsWith("/final");
    assertThat(result.redirects()).containsExactly("https://product.example/old");
  }

  @Test
  void redirectLoopIsUnknownNotConfirmedBroken() {
    server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/again"));
    server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/start"));
    assertThat(get("/start").classification()).isEqualTo("REDIRECT_LOOP");
  }

  @Test
  void redirectLimitIsBounded() {
    for (int i = 0; i < 6; i++)
      server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/" + (i + 1)));
    assertThat(get("/0").classification()).isEqualTo("REDIRECT_LIMIT");
    assertThat(server.getRequestCount()).isEqualTo(6);
  }

  @Test
  void refusesUnsafeRedirectBeforeNextConnection() {
    server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "file:///secret"));
    assertThat(get("/start").classification()).isEqualTo("UNSAFE_OR_MALFORMED_REDIRECT");
    assertThat(server.getRequestCount()).isEqualTo(1);
  }

  @Test
  void accessPolicyBlocksBeforeFetch() {
    assertThat(fetcher.fetch("https://product.example/", u -> false, u -> {}).classification())
        .isEqualTo("ROBOTS_OR_SCOPE_RESTRICTION");
    assertThat(server.getRequestCount()).isZero();
  }

  @Test
  void networkFailuresRemainUnverified() {
    assertFailure(new UnknownHostException(), "DNS_FAILURE");
    assertFailure(new javax.net.ssl.SSLHandshakeException("fixture"), "TLS_FAILURE");
    assertFailure(new SocketTimeoutException(), "TIMEOUT");
    assertFailure(new IOException(), "NETWORK_FAILURE");
  }

  void assertFailure(IOException error, String type) {
    var fixture =
        new SafeFetcher(
            uri -> {
              throw error;
            });
    var result = fixture.fetch("https://product.example/", u -> true, u -> {});
    assertThat(result.status()).isNull();
    assertThat(result.classification()).isEqualTo(type);
  }

  @Test
  void connectionTimeResolverRejectsPrivateTargets() {
    try (varClose f = new varClose(new SafeFetcher(Fixtures.settings()))) {
      var result = f.fetcher.fetch("http://127.0.0.1/", u -> true, u -> {});
      assertThat(result.classification()).isEqualTo("UNSAFE_DESTINATION");
      assertThat(result.status()).isNull();
    }
  }

  record varClose(SafeFetcher fetcher) implements AutoCloseable {
    public void close() {
      try {
        fetcher.close();
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
  }
}
