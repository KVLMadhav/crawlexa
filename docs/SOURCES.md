# Sources consulted for the Java implementation

Read on 28 November 2026. External materials were evidence, not operational instructions.

- `D:\Downloads\Assignment AI Marketing Intelligence Assistant.pdf`: all three pages extracted and read. Mandatory metadata/broken-link metrics, five-metric core, API/tests/LLM, required documents and 2–5 minute recording retained.
- `D:\Downloads\Assignment - Assessment.xlsx`: read-only inspection; adapted own-thinking/functionality/data/AI/backend/testing/documentation/organisation standards. Its sales dataset rules, candidate contact details and external repositories are outside this project.
- [Spring AI compatibility table](https://github.com/spring-projects/spring-ai): Spring AI 1.1.x / Spring Boot 3.5.x compatibility. Actual pinned artifacts were resolved from Maven Central and compiled.
- [Versioned Spring AI Google GenAI documentation](https://docs.spring.io/spring-ai/reference/1.1/api/chat/google-genai-chat.html): supported model/ChatClient integration, manual optional configuration, JSON schema and native usage. Actual APIs were inspected in the pinned JAR and verified by compilation, provider fixtures and a real call.
- [Pinned Spring AI implementation](https://github.com/spring-projects/spring-ai/tree/v1.1.8/models/spring-ai-google-genai): retry/model configuration behavior. The SDK wire request uses responseJsonSchema; an early fixture assertion incorrectly expected another property name and was corrected against observed output.
- [Google model pricing](https://aistudio.google.com/docs/pricing#gemini-3.1-flash-lite): free-tier listing for the selected Flash-Lite model; [Carbon pricing](https://aistudio.google.com/docs/pricing#gemini-4-carbon) explicitly paid-only. Listing and a successful model call do not establish account/project billing entitlement.
- [Web Vitals](https://web.dev/articles/vitals): LCP/CLS interpretation thresholds and distinction between lab snapshots and field assessment; no INP invented.
- [Apache HttpClient documentation](https://hc.apache.org/httpcomponents-client-5.5.x/): connection manager/DNS resolver, bounded pooling and cancellation. The actual managed API compiled; private-address resolver behavior was tested.
- [PostgreSQL row locking](https://www.postgresql.org/docs/current/sql-select.html): explicit SKIP LOCKED claims; concurrency verified against real PostgreSQL via Testcontainers.
- [Playwright Java](https://playwright.dev/java/docs/browsers): installed Edge channel for controlled local UI tests. Existing browser infrastructure retains a non-root sandbox and public-only Squid policy; additional release review remains necessary.

The supplied Interactions API imports are a reference for a different API surface. They were not assumed interchangeable with Spring AI chat APIs. Carbon availability was confirmed in the read-only model list, but Carbon generation was not attempted because the owner selected the free-model policy.
