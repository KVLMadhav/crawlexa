package com.signal;

import static com.signal.Domain.*;
import static org.assertj.core.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class PageParserTest {
  @Test
  void scopedHeaderDoesNotRestrictUnrelatedCrawlers() throws Exception {
    var response =
        Fixtures.result(
            Fixtures.URL,
            200,
            "<h1>Page</h1>",
            Map.of("x-robots-tag", List.of("googlebot: noindex, nofollow")));
    var page = new PageParser().parse(response, 0, List.of());
    assertThat(PageParser.noindex(page)).isFalse();
    assertThat(PageParser.restrictedFor(page, "googlebot")).isTrue();
    assertThat(PageParser.restrictedFor(page, "signalaudit")).isFalse();
  }

  @ParameterizedTest
  @CsvSource({"29,false", "30,true", "60,true", "61,false"})
  void titleBoundaries(int length, boolean pass) throws Exception {
    Page p = Fixtures.page("<title>" + "a".repeat(length) + "</title>");
    var report = Fixtures.report(List.of(p), List.of());
    assertThat(
            report.checks().stream().filter(c -> c.group() == 1).findFirst().orElseThrow().status())
        .isEqualTo(pass ? State.PASS : State.FAIL);
  }

  @ParameterizedTest
  @CsvSource({"69,false", "70,true", "160,true", "161,false"})
  void descriptionBoundaries(int length, boolean pass) throws Exception {
    Page p = Fixtures.page("<meta name='description' content='" + "a".repeat(length) + "'>");
    var c =
        Fixtures.report(List.of(p), List.of()).checks().stream()
            .filter(x -> x.group() == 1)
            .toList();
    assertThat(c.get(1).status()).isEqualTo(pass ? State.PASS : State.FAIL);
  }

  @Test
  void normalizesEntitiesWhitespaceAndUnicode() throws Exception {
    Page p = Fixtures.page("<title> A &amp; B&nbsp;  😀 \n C </title>");
    assertThat(p.title()).isEqualTo("A & B 😀 C");
    assertThat(p.titleLength()).isEqualTo(9);
    assertThat(PageParser.length("😀".repeat(30))).isEqualTo(30);
  }

  @Test
  void duplicatesAndEmptyDeclarationsFail() throws Exception {
    Page p =
        Fixtures.page(
            "<title> </title><title>"
                + "x".repeat(40)
                + "</title><meta name='description' content=''><meta NAME='DESCRIPTION' content='x'>");
    assertThat(p.titleDeclarations()).isEqualTo(2);
    assertThat(p.descriptionDeclarations()).isEqualTo(2);
    assertThat(Fixtures.report(List.of(p), List.of()).checks().stream().filter(c -> c.group() == 1))
        .allMatch(c -> c.status() == State.FAIL);
  }

  @Test
  void supportsBaseRelativeProtocolRelativeQueriesAndFragments() throws Exception {
    Page p =
        Fixtures.page(
            "<base href='https://product.example/catalog/'><a href='../Case?x=%2F#s'>A</a><a href='//product.example/C'>C</a><a href='/A#one'>1</a><a href='/A#two'>2</a><a href='mailto:a@b'>Mail</a>");
    assertThat(p.links())
        .containsExactly(
            "https://product.example/Case?x=%2F",
            "https://product.example/C", "https://product.example/A");
  }

  @Test
  void distinguishesMissingAltFromDecorativeEmptyAlt() throws Exception {
    Page p =
        Fixtures.page(
            "<h1>Main</h1><img src='a'><img alt='' src='b'><img alt='  Product  photo ' src='c'>");
    assertThat(p.images()).hasSize(3);
    assertThat(p.images().get(0).get("hasAlt")).isEqualTo(false);
    assertThat(p.images().get(1).get("hasAlt")).isEqualTo(true);
    assertThat(p.images().get(1).get("alt")).isEqualTo("");
    assertThat(p.images().get(2).get("alt")).isEqualTo("Product photo");
    assertThat(p.h1()).containsExactly("Main");
  }

  @ParameterizedTest
  @ValueSource(strings = {"noindex", "none", "nofollow, noindex", "NOINDEX, FOLLOW"})
  void indexingDirectives(String directive) throws Exception {
    assertThat(
            PageParser.noindex(Fixtures.page("<meta name='robots' content='" + directive + "'>")))
        .isTrue();
  }

  @Test
  void googlebotMetadataIsReportedSeparately() throws Exception {
    var p = Fixtures.page("<meta name='googlebot' content='noindex'>");
    assertThat(PageParser.noindex(p)).isFalse();
    assertThat(p.directives()).contains("googlebot:noindex");
  }

  @Test
  void htmlAndHeaderCanonicalsAreCombined() throws Exception {
    var result =
        Fixtures.result(
            Fixtures.URL,
            200,
            "<link rel='canonical' href='/a'>",
            Map.of("link", List.of("<https://product.example/b>; rel=canonical")));
    var page = new PageParser().parse(result, 0, List.of());
    assertThat(page.canonicals())
        .containsExactly("https://product.example/a", "https://product.example/b");
  }
}
