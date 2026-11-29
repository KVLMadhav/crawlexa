package com.signal;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.AriaRole;
import java.nio.file.*;
import java.util.*;

/**
 * Explicit live verification helper, never discovered by Surefire or Failsafe. No provider key
 * enters this process.
 */
public final class LiveReview {
  public static void main(String[] args) throws Exception {
    String mode = System.getProperty("signal.review", "status"), base = "http://127.0.0.1:8095";
    String password = System.getenv("SIGNAL_REVIEW_PASSWORD");
    if (password == null)
      throw new IllegalStateException(
          "A local review password is required through the environment");
    Path output = Path.of("D:/ChatGPT/AI-Marketing/reports"),
        temp = Path.of("D:/Codex-temp/signal-java");
    try (var playwright = Playwright.create();
        var browser =
            playwright
                .chromium()
                .launch(new BrowserType.LaunchOptions().setChannel("msedge").setHeadless(true))) {
      var context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 1000));
      var page = context.newPage();
      page.setDefaultTimeout(15000);
      page.navigate(base + "/login");
      page.locator("#username").fill("owner@signal.local");
      page.locator("#password").fill(password);
      page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Sign in").setExact(true))
          .click();
      page.waitForURL(base + "/");
      if (mode.equals("start")) {
        page.locator("#url").fill("https://plausible.io/");
        page.locator(".advanced > summary").click();
        page.locator("#exclusions").fill("/login, /register, /docs, /blog");
        page.locator("#submit-audit").click();
        page.waitForURL("**/audits/*");
        String id = page.url().substring(page.url().lastIndexOf('/') + 1);
        Files.writeString(temp.resolve("live-audit-id.txt"), id);
        System.out.println("Saved real audit " + id);
        return;
      }
      String id = Files.readString(temp.resolve("live-audit-id.txt")).trim();
      if (mode.equals("benchmark")) {
        List<Double> timings = new ArrayList<>();
        long bytes = 0;
        for (int i = 0; i < 50; i++) {
          long began = System.nanoTime();
          var result =
              context
                  .request()
                  .get(base + (i % 2 == 0 ? "/api/v1/audits/" + id : "/api/v1/audits?page=0"));
          if (result.status() != 200)
            throw new IllegalStateException("Read benchmark returned a failed response");
          bytes += result.body().length;
          timings.add((System.nanoTime() - began) / 1_000_000.0);
          result.dispose();
        }
        timings.sort(Double::compare);
        Map<String, Object> measurement =
            Map.of(
                "timestamp",
                java.time.Instant.now().toString(),
                "requests",
                50,
                "concurrency",
                1,
                "successful",
                50,
                "responseBytes",
                bytes,
                "medianMs",
                timings.get(24),
                "p95Ms",
                timings.get(47),
                "scope",
                "Alternating saved-report and one-row history reads over loopback; not crawler throughput or production capacity");
        Files.writeString(
            output.resolve("java-local-benchmark.json"), Fixtures.JSON.write(measurement));
        System.out.println(Fixtures.JSON.write(measurement));
        return;
      }
      page.navigate(base + "/audits/" + id);
      if (mode.equals("recommend")) {
        page.locator("#recommend").click();
        System.out.println("Requested one quota-accounted Gemini generation.");
      }
      page.waitForCondition(() -> page.locator("#metrics .metric").count() == 8);
      var response = context.request().get(base + "/api/v1/audits/" + id);
      var view = Fixtures.JSON.read(response.text(), Audits.View.class);
      Files.writeString(output.resolve("java-plausible-live.json"), response.text());
      if (view.report() != null)
        System.out.println(
            "Measurement="
                + view.status()
                + "; AI="
                + view.aiStatus()
                + "; pages="
                + view.report().pages().size()
                + "; destinations="
                + view.report().links().size()
                + "; requests="
                + view.report().requests()
                + "; core="
                + view.report().core().value()
                + "; extended="
                + view.report().extended().value()
                + "; labs="
                + view.report().performance().size());
      page.screenshot(
          new Page.ScreenshotOptions()
              .setPath(output.resolve("java-ui/live-desktop.png"))
              .setFullPage(true));
      page.setViewportSize(390, 844);
      page.screenshot(
          new Page.ScreenshotOptions()
              .setPath(output.resolve("java-ui/live-mobile.png"))
              .setFullPage(true));
      page.navigate(base + "/admin");
      page.screenshot(
          new Page.ScreenshotOptions()
              .setPath(output.resolve("java-ui/live-workspace.png"))
              .setFullPage(true));
      context.close();
    }
  }
}
