package com.signal;

import jakarta.annotation.PreDestroy;
import java.io.*;
import java.net.*;
import java.time.Instant;
import java.util.*;
import java.util.function.*;
import java.util.zip.GZIPInputStream;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.*;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

@Component
public class SafeFetcher {
  public static final String USER_AGENT = "CrawlexaAudit/1.0";
  public static final int BODY_LIMIT = 2 * 1024 * 1024;

  public record Response(
      int status, Map<String, List<String>> headers, byte[] body, boolean truncated) {
    public String header(String name) {
      return String.join(",", headers.getOrDefault(name.toLowerCase(Locale.ROOT), List.of()));
    }
  }

  public record Result(
      String original,
      String url,
      Integer status,
      String classification,
      List<String> redirects,
      Map<String, List<String>> headers,
      byte[] body,
      boolean truncated,
      Instant timestamp) {
    public String header(String name) {
      return String.join(",", headers.getOrDefault(name.toLowerCase(Locale.ROOT), List.of()));
    }

    public boolean ok() {
      return status != null && status >= 200 && status < 300 && "WORKING".equals(classification);
    }
  }

  @FunctionalInterface
  public interface Transport {
    Response get(URI uri) throws IOException;
  }

  private final CloseableHttpClient client;
  private final Transport transport;
  private final java.util.concurrent.ScheduledExecutorService cancellations =
      java.util.concurrent.Executors.newSingleThreadScheduledExecutor(
          r -> {
            Thread t = new Thread(r, "fetch-deadlines");
            t.setDaemon(true);
            return t;
          });
  private final java.util.concurrent.ThreadPoolExecutor dnsExecutor =
      new java.util.concurrent.ThreadPoolExecutor(
          2,
          2,
          0,
          java.util.concurrent.TimeUnit.SECONDS,
          new java.util.concurrent.ArrayBlockingQueue<>(4),
          r -> {
            Thread t = new Thread(r, "bounded-dns");
            t.setDaemon(true);
            return t;
          },
          new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());

  @org.springframework.beans.factory.annotation.Autowired
  public SafeFetcher(Settings settings) {
    var resolver =
        new DnsResolver() {
          @Override
          public InetAddress[] resolve(String host) throws UnknownHostException {
            java.util.concurrent.Future<InetAddress[]> lookup;
            try {
              lookup = dnsExecutor.submit(() -> InetAddress.getAllByName(host));
            } catch (java.util.concurrent.RejectedExecutionException e) {
              throw new UnknownHostException("DNS capacity reached");
            }
            InetAddress[] ips;
            try {
              ips = lookup.get(2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
              lookup.cancel(true);
              Thread.currentThread().interrupt();
              throw Failure.stopped();
            } catch (java.util.concurrent.ExecutionException
                | java.util.concurrent.TimeoutException e) {
              lookup.cancel(true);
              throw new UnknownHostException("DNS failed or timed out");
            }
            for (InetAddress ip : ips)
              if (!Urls.publicAddress(ip))
                throw new Failure(
                    "UNSAFE_DESTINATION", "Private or reserved address blocked.", 422, false);
            return ips;
          }

          @Override
          public String resolveCanonicalHostname(String host) {
            return host;
          }
        };
    var manager =
        PoolingHttpClientConnectionManagerBuilder.create()
            .setDnsResolver(resolver)
            .setMaxConnTotal(8)
            .setMaxConnPerRoute(2)
            .setDefaultConnectionConfig(
                ConnectionConfig.custom()
                    .setConnectTimeout(Timeout.ofSeconds(settings.fetchSeconds()))
                    .setSocketTimeout(Timeout.ofSeconds(settings.fetchSeconds()))
                    .build())
            .build();
    client =
        HttpClients.custom()
            .setConnectionManager(manager)
            .disableRedirectHandling()
            .disableAutomaticRetries()
            .disableCookieManagement()
            .disableContentCompression()
            .setUserAgent(USER_AGENT)
            .setDefaultRequestConfig(
                RequestConfig.custom()
                    .setConnectionRequestTimeout(Timeout.ofSeconds(3))
                    .setResponseTimeout(Timeout.ofSeconds(settings.fetchSeconds()))
                    .build())
            .build();
    transport =
        uri -> {
          var request = new HttpGet(uri);
          var expired = new java.util.concurrent.atomic.AtomicBoolean();
          var abort =
              cancellations.schedule(
                  () -> {
                    expired.set(true);
                    request.cancel();
                  },
                  settings.fetchSeconds(),
                  java.util.concurrent.TimeUnit.SECONDS);
          try {
            return client.execute(
                request,
                response -> {
                  Map<String, List<String>> headers = new HashMap<>();
                  for (var h : response.getHeaders())
                    headers
                        .computeIfAbsent(
                            h.getName().toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                        .add(h.getValue());
                  if (response.getEntity() == null)
                    return new Response(response.getCode(), headers, new byte[0], false);
                  try (InputStream raw = response.getEntity().getContent()) {
                    return boundedBody(response.getCode(), headers, raw);
                  }
                });
          } catch (IOException e) {
            if (expired.get()) throw new java.net.SocketTimeoutException("Absolute fetch deadline");
            throw e;
          } finally {
            abort.cancel(false);
          }
        };
  }

  // Package-private fixture transport: no application property can disable network protection.
  SafeFetcher(Transport fixture) {
    this.client = null;
    this.transport = fixture;
  }

  static Response boundedBody(int status, Map<String, List<String>> headers, InputStream raw)
      throws IOException {
    byte[] compressed = raw.readNBytes(BODY_LIMIT + 1);
    boolean truncated = compressed.length > BODY_LIMIT;
    byte[] body = compressed;
    boolean gzip =
        String.join("", headers.getOrDefault("content-encoding", List.of())).contains("gzip")
            || compressed.length > 2 && (compressed[0] & 255) == 31 && (compressed[1] & 255) == 139;
    if (gzip)
      try (var zip = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
        body = zip.readNBytes(BODY_LIMIT + 1);
        truncated |= body.length > BODY_LIMIT;
      }
    return new Response(
        status, headers, Arrays.copyOf(body, Math.min(body.length, BODY_LIMIT)), truncated);
  }

  public Result fetch(String value, Predicate<String> allowed, Consumer<String> beforeRequest) {
    List<String> redirects = new ArrayList<>();
    String current = value;
    Set<String> seen = new HashSet<>();
    try {
      for (int count = 0; count <= 5; count++) {
        current = Urls.publicUri(current).toASCIIString();
        if (!seen.add(current)) return failure(value, current, "REDIRECT_LOOP", redirects);
        if (!allowed.test(current))
          return failure(value, current, "ROBOTS_OR_SCOPE_RESTRICTION", redirects);
        beforeRequest.accept(current);
        Response r = transport.get(URI.create(current));
        if (Set.of(301, 302, 303, 307, 308).contains(r.status())) {
          String next = Urls.resolve(current, r.header("location"));
          if (r.header("location").isBlank() || next == null)
            return failure(value, current, "UNSAFE_OR_MALFORMED_REDIRECT", redirects);
          redirects.add(current);
          current = next;
          if (count == 5) return failure(value, current, "REDIRECT_LIMIT", redirects);
          continue;
        }
        return new Result(
            value,
            current,
            r.status(),
            r.status() >= 400 && r.status() <= 599
                ? "HTTP_ERROR"
                : r.status() >= 200 && r.status() < 300 ? "WORKING" : "UNEXPECTED_HTTP_STATUS",
            List.copyOf(redirects),
            r.headers(),
            r.body(),
            r.truncated(),
            Instant.now());
      }
    } catch (Failure e) {
      if (e.code.equals("LEASE_OR_CANCELLATION")) throw e;
      return failure(value, current, e.code, redirects);
    } catch (UnknownHostException e) {
      return failure(value, current, "DNS_FAILURE", redirects);
    } catch (javax.net.ssl.SSLException e) {
      return failure(value, current, "TLS_FAILURE", redirects);
    } catch (java.net.SocketTimeoutException | java.net.http.HttpTimeoutException e) {
      return failure(value, current, "TIMEOUT", redirects);
    } catch (IOException e) {
      return failure(value, current, "NETWORK_FAILURE", redirects);
    }
    return failure(value, current, "REDIRECT_LIMIT", redirects);
  }

  private Result failure(String original, String url, String classification, List<String> chain) {
    return new Result(
        original,
        url,
        null,
        classification,
        List.copyOf(chain),
        Map.of(),
        new byte[0],
        false,
        Instant.now());
  }

  @PreDestroy
  void close() throws IOException {
    cancellations.shutdownNow();
    dnsExecutor.shutdownNow();
    if (client != null) client.close();
  }
}
