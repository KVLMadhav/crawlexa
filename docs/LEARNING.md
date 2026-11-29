# Learn Java using this working project

These exercises are **pending owner work**. Predict first, make one small change, then verify without asking AI to supply the answer. Start with lesson 1; you do not need to finish every lesson before using the application. Commands assume `D:\ChatGPT\AI-Marketing`, JDK 21, and Docker for integration tests.

## 1. Variables, strings, conditions and methods

`PageParser.length` turns normalized text into a code-point count. A variable names a value; a method accepts input and returns a result.

```java
String s = normalized(text);
return s.codePointCount(0, s.length());
```

Predict the result for `"😀"` and `" A  B "`. Modify `PageParserTest` to add `"e\u0301"` and predict its code-point count. Independently run `mvnw.cmd -Dtest=PageParserTest test`. Explain why Java's UTF-16 length differs from the chosen measurement and why the title rule uses inclusive bounds.

## 2. Classes, records, collections and interfaces

`Domain.Link` is an immutable data carrier. `Set<String>` deduplicates referring pages, while `List<String>` preserves redirect order. `SafeFetcher.Transport` is the boundary between policy and HTTP execution.

```java
public interface Transport {
  Response get(URI uri) throws IOException;
}
```

Predict whether two links to `/gone#one` and `/gone#two` need two HTTP resources. Add a duplicate referring link to the crawler fixture. Verify that the destination remains unique and both distinct referring pages remain stored in `PostgresIT.completeCrawlerDetectsBadLinksAndPreservesEveryReferrer`.

## 3. Exceptions and resource cleanup

A failed request must not become a pass. `SafeFetcher` classifies failures and releases response streams even when parsing fails.

```java
try (InputStream raw = response.getEntity().getContent()) {
  return boundedBody(response.getCode(), headers, raw);
}
```

Predict the classification for a timeout and why its HTTP status is null. Add an IOException fixture and run `FetcherTest`. Verify that no failing network operation produces `WORKING`, and explain what try-with-resources closes. Interruption is restored and stops work rather than silently continuing.

## 4. HTTP, HTML and URIs

HTTP gives transport status; Jsoup extracts HTML. A fragment is a location inside a resource. Paths and query strings can carry different meaning even when they look similar.

```java
return publicUri(URI.create(base).resolve(href.trim()).toString()).toASCIIString();
```

Predict how `../Case/?x=%2F#part` resolves from a catalog URL. Add a URI test proving `/Case` is different from `/case`. Run `UrlsTest` and inspect the actual assertion. Explain why GET is authoritative and why a 200 page saying “not found” would need a separately labeled soft-404 heuristic.

## 5. Spring controllers, services and dependency injection

Spring constructs objects and supplies their dependencies. A controller handles HTTP; a service owns a use case. The API constructor is intentionally simple:

```java
public Api(Audits audits) {
  this.audits = audits;
}
```

Predict which layer should calculate a score. Add one safe validation message in the audit service and verify the corresponding API test. Read the constructor-injection failure in AI_USAGE.md and explain why successful compilation did not prove a working Spring application context.

## 6. PostgreSQL, transactions and leases

A transaction groups writes into one commit. Job selection uses PostgreSQL locking; network operations happen after the claim transaction.

```sql
FOR UPDATE OF j SKIP LOCKED
```

Predict why two workers should not both own the same job. Change a test lease expiry to the past, run the stale-writer integration test, and inspect the new lease UUID. Independently explain why the old UUID must fail its update even if the old worker eventually finishes.

## 7. Threads, concurrency and bounded work

Threads allow independent work; they do not automatically limit deployment-wide load. `Worker` prevents duplicate local polling, while PostgreSQL limits claims across JVMs. HTTP fetching is sequential within each audit to keep load predictable.

```java
if (stopping || !settings.worker() || !running.compareAndSet(false, true)) return;
```

Predict what happens when three workers contend for three measurement jobs with a global capacity of two. Run that integration test and verify two unique claims and one empty claim. Add one more job in the fixture and explain why the queue is durable even when no worker has capacity.

## 8. Idempotency versus caching

Idempotency prevents the same intended submission from creating duplicate jobs. A recommendation cache reuses a validated answer for equivalent evidence. They have different keys and lifetimes.

```java
if (!hash.equals(old.getFirst().get("request_hash")))
  throw new Failure("IDEMPOTENCY_CONFLICT", /* safe message */ "Conflicting request", 409, false);
```

Predict same key/same body versus same key/different body. Independently run the concurrent idempotency tests. Modify only the URL in the conflict fixture and confirm 409. Then explain why clicking “Fresh audit” must create a new key even when the website URL stays the same.

## 9. Spring AI and token budgets

The provider uses Spring AI's supported model abstraction. Java sends grouped finding IDs and code-authored summaries; Gemini returns explanations.

```java
ChatClient.create(model).prompt().system(SYSTEM).user(evidence).call().chatResponse();
```

Predict whether viewing an export should consume tokens. Run the cache/no-generation integration test. Change a fixture's finding ID to an unknown value and verify rejection. Inspect the saved native usage: input/output/total were returned, thinking/cache counts were absent. Explain why absent is not the same as zero and why the reservation estimate exceeds the actual input count.

## 10. Unit, integration and browser tests

Unit tests isolate arithmetic/parsing. MockWebServer exercises HTTP/provider behavior locally. Testcontainers verifies actual PostgreSQL SQL and locking. Playwright drives the real interface against a test application.

```powershell
.\mvnw.cmd -Dtest=FetcherTest,MetricsTest test
.\mvnw.cmd verify '-Dsignal.browser=true'
```

Predict which test can prove PostgreSQL SKIP LOCKED behavior. Change one fixture from 200 to 404 and observe the expected outcome. Independently inspect Surefire and Failsafe counts; do not call a skipped browser check passed. Explain why none of these mocked provider tests alone proves the real key/model worked.

## 11. Debugging and logs

Use the stable error code and correlation ID to connect a UI problem to safe server diagnostics. A symptom may come from configuration, code, platform behavior or an upstream service.

```java
request.setAttribute("correlationId", id);
response.setHeader("X-Correlation-ID", id);
```

Predict the difference between INVALID_REQUEST and DATABASE_UNAVAILABLE. Submit a malformed public URL, inspect the response in browser developer tools and find its correlation header. Make one validation message clearer and verify its test. Do not enable secret-bearing provider wire logs.

## 12. Interface and accessibility

Labels describe controls, focus styles show keyboard position, and status text explains meaning beyond color. Dynamic evidence uses `textContent` rather than inserting crawled HTML into the application.

```javascript
e.textContent = text;
```

Predict what happens if an audited title contains `<script>`. Inspect the rendered evidence and verify it appears as text. Navigate the URL form and report filter with the keyboard, then inspect a 390px-wide report. Make one wording improvement and rerun the browser scenario. The existing screenshots and overflow assertions are useful evidence, not a substitute for a full accessibility review.

## Record your contribution

Write your own short observation: prediction, command you ran, actual result, one change you made, and why the result makes sense. Add it to your submission only after doing it. This is stronger evidence of ownership than claiming to understand generated code without checking it.
