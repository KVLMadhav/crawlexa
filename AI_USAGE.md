# AI usage and ownership

Codex generated and revised the Java application, interface, tests, documentation and verification helpers. It inspected the supplied PDF/workbook, consulted official Spring/Google/Web Vitals sources, used Maven/JUnit/Testcontainers/Playwright, and ran Docker/PostgreSQL checks. The Sites skill guided local interface work; the PDF and spreadsheet skills guided source inspection. No website or repository was published.

Gemini's role inside the product is narrower: it explains stored findings through Spring AI. It neither crawls nor calculates measurements/scores. A real authorized Flash-Lite generation produced grounded advice; usage is recorded in RESULTS.md. Normal tests use provider fixtures instead of live calls.

**Concrete poor AI choices and fixes:**

1. The inherited project used Python despite the owner's Java-first intent. This mismatch was found by inspecting the existing README/source. The active application was replaced with Java; the earlier work was preserved under `legacy-python` rather than represented as satisfying the Java request.
2. An early Java fetcher had both production and fixture constructors without an explicit injection annotation. Compilation and unit tests passed, but the full Spring/PostgreSQL context failed with “No default constructor found.” The production constructor was marked for injection, then the full context tests passed.
3. Browser setup attempted unnecessary browser downloads even though Edge was installed. A thread dump located the wait in Playwright's installer. Browser downloads were disabled and the installed Edge channel was used. A subsequent Windows build also exposed a running-JAR lock; the local start helper now copies the JAR to a runtime location before launch.

**Independent owner contribution: pending.** No human-written code, completed exercise, understanding, or independent verification is invented. Suggested contribution: manually inspect the saved `/gone` fixture's final HTTP status and both referring pages; predict why a working redirect is not broken; then change one metadata boundary test and explain its result without asking AI for the answer. Record your own observation before submission.

With another day: adversarial DNS/browser egress tests, broader crash/recovery/load and outage tests, a formal accessibility pass, image/dependency security review, and a recorded owner-led demo. The expanded request exceeds the original brief's expected 4–6 hours. Test evidence is documented honestly; no guaranteed official score is claimed.
