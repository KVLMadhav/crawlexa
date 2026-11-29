# Learn by changing a real audit

These are exercises, not claims about work the owner has completed. Use a branch,
small fixture changes and local tests. Never put an API key in an exercise or chat.

## Strings and conditions

`app/extract.py:text` uses `" ".join(value.split())` to normalize whitespace.
`app/metrics.py` checks `30 <= len(title) <= 60` for the assignment convention.
Predict: does a title of exactly 60 characters pass? Modify: change a fixture from
29 to 30 characters. Independently verify: count the normalized characters and run
`pytest -q tests/test_metrics.py -k title_boundaries`.

## Functions, lists and dictionaries

`extract()` returns a dictionary containing `titles`, a list. Duplicate tags remain
separate entries, so `len(values) == 1` matters. Predict: what happens with two
identical valid titles? Modify: add a duplicate title fixture. Verify: inspect the
returned list and explain why the title check fails without changing the description.

## HTML and HTTP

An `<img alt="">` differs from `<img>`. A final HTTP 403 is a 4xx result even if it
means restricted access. Predict: is an empty alt necessarily wrong? Modify: add
one missing-alt image and one decorative image to a fixture. Verify: check separate
missing/empty/nonempty counts; use the controlled crawler test to inspect a 403.

## Crawling and URLs

`normalize_url()` removes fragments while preserving query order and path case.
`Robots.allowed()` is consulted before content is fetched. Predict: are `/Product`
and `/product` identical in this project? Modify: add a relative link under a base
element. Verify: calculate its resolved URL yourself, then compare with extraction.

## APIs and JSON

`POST /api/v1/audits` returns 202 and an ID; a later GET returns saved results.
Predict: why can an accepted audit still be queued? Modify: send an invalid scheme
through the API test. Verify: confirm the structured error contains a safe message,
stable code and request ID, and that the job count did not increase.

## Database persistence

`Audit`, `Job`, and `User` are ordinary SQLAlchemy models. Reports survive process
restarts because PostgreSQL stores them. Predict: does reloading a page require a
new crawl? Modify: create a second local user with the CLI. Verify: they cannot fetch
the first member's report/export unless given the administrator role.

## Async work and parallel processes

`await fetcher.get()` yields while waiting for the network. Separate worker processes
coordinate through PostgreSQL rather than sharing Python variables. Predict: can
two workers both claim the same live lease? Modify: run the concurrent-claim test
with an extra queued job. Verify: check distinct job IDs and the two-active-job cap.

## Idempotency and caching

The request key identifies one intended mutation; a recommendation cache identifies
reusable validated advice. Predict: what happens if the same request key has a new
URL? Modify: change the request body in the idempotency test. Verify: expect 409,
then use a new key and confirm a new audit ID. A cache hit should not call Gemini.

## Exceptions and retries

`FetchError`, `LostLease`, and `Cancelled` describe distinct situations. Unknown
network outcomes remain unknown. Predict: should a timeout count as a working link?
Modify: add a timed-out destination to the controlled transport. Verify: its unknown
check lowers completeness without becoming a pass. AI uncertainty holds a reservation.

## Tokens and quotas

`reserve()` uses a database lock before a generation. The app uses a conservative
UTF-8 byte bound including the system prompt/schema, then records provider usage.
Predict: can two different keys bypass the Google-project budget? Modify: lower a
local quota in a test environment. Verify: the next reservation is denied without
a provider request. Never increase limits above the account's verified allowance.

## Testing and debugging

Read a failing assertion before editing code. In `test_score_independent_arithmetic`,
75 and 0 average to 37.5; unknown is not another passing group. Predict the result
with pencil and paper. Modify: turn one metadata pass into a fail. Verify: calculate
the new group average independently, then compare with pytest. Record your own result.

## Interface structure and accessibility

Jinja templates define semantic markup, CSS controls layout, and `app.js` submits and
polls with backoff. Predict: what should happen if the network disconnects after 202?
Modify: add clearer help text without adding an LLM call. Verify: navigate using Tab,
open evidence with Enter, check visible focus, zoom to 200%, and inspect the mobile
layout. Confirm your wording still explains what to do next without technical jargon.

First independent checkpoint: explain `group_score()` in your own words and change
one boundary fixture live. Keep your explanation separate from AI_USAGE.md until you
have actually completed it.
