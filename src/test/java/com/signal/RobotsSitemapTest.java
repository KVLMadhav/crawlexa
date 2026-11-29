package com.signal;

import static org.assertj.core.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.*;

class RobotsSitemapTest {
  @Test
  void longestRuleAndAgentSpecificity() {
    var r =
        new Robots(
            Fixtures.result(
                Fixtures.URL + "robots.txt",
                200,
                "User-agent: *\nDisallow: /private\nAllow: /private/public\nUser-agent: CrawlexaAudit\nDisallow: /hidden\nSitemap: https://product.example/sitemap.xml",
                Map.of()));
    assertThat(r.allowed(Fixtures.URL + "private", "OtherBot")).isFalse();
    assertThat(r.allowed(Fixtures.URL + "private/public", "OtherBot")).isTrue();
    assertThat(r.allowed(Fixtures.URL + "private", SafeFetcher.USER_AGENT)).isTrue();
    assertThat(r.allowed(Fixtures.URL + "hidden", SafeFetcher.USER_AGENT)).isFalse();
    assertThat(r.sitemaps).hasSize(1);
  }

  @Test
  void wildcardEndAndAllowTie() {
    var r =
        new Robots(
            Fixtures.result(
                Fixtures.URL,
                200,
                "User-agent: *\nDisallow: /*.pdf$\nDisallow: /ok\nAllow: /ok",
                Map.of()));
    assertThat(r.allowed(Fixtures.URL + "a.pdf", "Bot")).isFalse();
    assertThat(r.allowed(Fixtures.URL + "a.pdf?download=1", "Bot")).isTrue();
    assertThat(r.allowed(Fixtures.URL + "ok", "Bot")).isTrue();
  }

  @Test
  void inaccessibleRobotsAreUnknownAndConservative() {
    var r = new Robots(Fixtures.result(Fixtures.URL, 503, "", Map.of()));
    assertThat(r.known).isFalse();
    assertThat(r.allowed(Fixtures.URL, "Bot")).isFalse();
  }

  @Test
  void missingRobotsAllowsCrawl() {
    var r = new Robots(Fixtures.result(Fixtures.URL, 404, "", Map.of()));
    assertThat(r.known).isTrue();
    assertThat(r.allowed(Fixtures.URL, "Bot")).isTrue();
  }

  @Test
  void namespaceUrlsetsAndIndexes() throws Exception {
    var s = new Sitemaps();
    assertThat(
            s.parse(
                    "<urlset xmlns='http://www.sitemaps.org/schemas/sitemap/0.9'><url><loc>https://product.example/</loc></url></urlset>"
                        .getBytes())
                .locations())
        .containsExactly(Fixtures.URL);
    assertThat(
            s.parse(
                    "<sitemapindex><sitemap><loc>https://product.example/a.xml</loc></sitemap></sitemapindex>"
                        .getBytes())
                .index())
        .isTrue();
  }

  @Test
  void refusesXxeAndMalformedXml() {
    var s = new Sitemaps();
    assertThatThrownBy(
            () ->
                s.parse(
                    "<!DOCTYPE x [<!ENTITY secret SYSTEM 'file:///secret'>]><urlset><url><loc>&secret;</loc></url></urlset>"
                        .getBytes()))
        .isInstanceOf(Exception.class);
    assertThatThrownBy(() -> s.parse("<urlset><url>".getBytes())).isInstanceOf(Exception.class);
  }

  @Test
  void boundedTraversalDeduplicatesCycles() {
    var s = new Sitemaps();
    var r =
        s.inspect(
            "https://product.example",
            Fixtures.robots(),
            url ->
                Fixtures.result(
                    url,
                    200,
                    "<sitemapindex><sitemap><loc>https://product.example/sitemap.xml</loc></sitemap></sitemapindex>",
                    Map.of()));
    assertThat(r.files()).hasSize(1);
    assertThat(r.urls()).isEmpty();
  }

  @Test
  void traversalCapsFilesAndDisclosesPartial() {
    var s = new Sitemaps();
    var r =
        s.inspect(
            "https://product.example",
            Fixtures.robots(),
            url -> {
              StringBuilder xml = new StringBuilder("<sitemapindex>");
              for (int i = 0; i < 20; i++)
                xml.append("<sitemap><loc>https://product.example/")
                    .append(i)
                    .append(".xml</loc></sitemap>");
              return Fixtures.result(url, 200, xml + "</sitemapindex>", Map.of());
            });
    assertThat(r.files()).hasSizeLessThanOrEqualTo(8);
    assertThat(r.complete()).isFalse();
  }
}
