package com.signal;

import static org.assertj.core.api.Assertions.*;

import java.net.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class UrlsTest {
  @ParameterizedTest
  @ValueSource(
      strings = {
        "file:///etc/passwd",
        "ftp://example.com/a",
        "https://user:pass@example.com",
        "https://example.com:8443",
        "javascript:alert(1)",
        "https://example.com./",
        "https://[fe80::1%25eth0]/",
        "/relative",
        "https://example.com/\nsecret"
      })
  void refusesUnsafeSyntax(String value) {
    assertThatThrownBy(() -> Urls.publicUri(value)).isInstanceOf(Failure.class);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "127.0.0.1",
        "10.1.2.3",
        "172.16.0.1",
        "192.168.0.1",
        "169.254.169.254",
        "100.64.0.1",
        "0.0.0.0",
        "224.0.0.1",
        "192.0.2.1",
        "198.51.100.1",
        "203.0.113.1",
        "::1",
        "fc00::1",
        "fe80::1",
        "::ffff:127.0.0.1",
        "2001:db8::1",
        "2002::1234"
      })
  void refusesPrivateAndReservedDestinations(String ip) throws Exception {
    assertThat(Urls.publicAddress(InetAddress.getByName(ip))).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"8.8.8.8", "1.1.1.1", "2606:4700:4700::1111"})
  void permitsGlobalAddresses(String ip) throws Exception {
    assertThat(Urls.publicAddress(InetAddress.getByName(ip))).isTrue();
  }

  @Test
  void preservesMeaningfulUriParts() {
    assertThat(Urls.publicUri("HTTPS://EXAMPLE.COM/A%2FB?q=%23&a=1#section").toString())
        .isEqualTo("https://example.com/A%2FB?q=%23&a=1");
    assertThat(Urls.resolve("https://example.com/a/b", "../Case/?x=1#part"))
        .isEqualTo("https://example.com/Case/?x=1");
    assertThat(Urls.resolve("https://example.com/", "//example.com/C"))
        .isEqualTo("https://example.com/C");
  }

  @Test
  void keepsQueryOrderAndTrailingSlash() {
    assertThat(Urls.publicUri("https://example.com/x?b=2&a=1"))
        .isNotEqualTo(Urls.publicUri("https://example.com/x/?b=2&a=1"));
  }
}
