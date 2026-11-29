# Finish the submission with your own evidence

Engineering verification and owner understanding are separate. Complete these in
order. Never describe an exercise as completed until you have actually done it.

## 1. Understand the core flow (about 20 minutes)

Read `app/extract.py`, `app/metrics.py`, `app/scoring.py`, then `app/ai.py`.
Explain these four points in your own words:

- Extraction normalizes and records evidence.
- Metric code assigns pass, fail, unknown, advisory or N/A.
- Scoring averages measurable metric groups equally and discloses coverage.
- Gemini proposes actions referencing findings; it cannot change measurements.

Use docs/LEARNING.md for jobs, databases and networking afterward. You do not need
to understand the entire deployment before understanding a title-length check.

## 2. Make one independent check (about 15 minutes)

Without AI, predict whether titles of 29, 30, 60 and 61 characters pass. Run:

```powershell
Set-Location 'D:\ChatGPT\AI-Marketing'
.\.venv\Scripts\pytest.exe -q tests/test_metrics.py -k title_boundaries
```

Use your installed environment path from README.md if different. Then calculate
this on paper: one group has three passes and one fail; another has one fail; the
rest are unknown. Explain why the measured average is 37.5 and must be provisional.
Keep your prediction, observed output and explanation in your own notes. Current
owner completion: **pending**.

## 3. Verify one real Gemini request

Follow README.md's Gemini steps. Put the key only in local server `.env`, never in
chat. Confirm model availability, free-tier eligibility and your Google-project
limits before enabling generation. Configure the lower application ceilings.
Request advice once on a completed audit. Check action finding IDs, stored evidence
and actual provider usage in Workspace. Record the outcome, model and timestamp
without the key. A blocked/unavailable result is not a successful provider check.
Current status: **requires owner configuration**.

## 4. Demonstrate your understanding (about four minutes)

Use docs/DEMO.md. Show a real report, evidence, score limitations, a handled invalid
request and representative tests. Demonstrate a small fixture/code change you
understand. Explain your independent check honestly. Hide credentials while recording.
Current status: **no owner recording exists**.

## 5. Review the final claims

Read RESULTS.md, VERIFICATION.md, DECISIONS.md and AI_USAGE.md. Replace pending
owner items only with your own completed evidence. Local tests do not establish
production readiness, real provider access or independent owner understanding.
