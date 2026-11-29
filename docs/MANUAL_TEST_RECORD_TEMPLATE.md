# Your manual test record

Copy this file for your own run. These are **not completed owner tests**. Use PASS, FAIL, or NOT TESTED and attach evidence for a failure.

- Date/time and timezone:
- Your name:
- App/code version:
- Worker page/destination/request limits:
- Browser measurement enabled and tool/profile:
- AI enabled/model/local allowance (never record the key):
- Website and audit ID:
- JSON/CSV/screenshot locations:

| Test group | What to check | Actual outcome/evidence | Your result |
|---|---|---|---|
| Startup | Containers running, readiness UP, login responds | | NOT TESTED |
| Authentication | Correct password works; wrong password rejected; private window protected | | NOT TESTED |
| Submission | One intended POST, durable ID, clear validation | | NOT TESTED |
| Refresh/reconnect | Same ID, no duplicate creation | | NOT TESTED |
| Progress | Real stage/counts; queued versus running is clear | | NOT TESTED |
| Metadata | Text, lengths, duplicates and range boundaries | | NOT TESTED |
| Links | 200 working, final 404/500 confirmed, redirect outcomes, referrers | | NOT TESTED |
| Access/indexing | Robots, generic/scoped noindex, intentional exclusions | | NOT TESTED |
| Canonicals | Targets, missing advisory, conflicts/broken/cycles via fixtures | | NOT TESTED |
| Performance | Real measured URL/LCP/CLS/run/tool; unavailable remains unknown | | NOT TESTED |
| H1 | Count and nonempty text; absent/multiple convention | | NOT TESTED |
| Images | Missing alt versus decorative empty; N/A with no images | | NOT TESTED |
| Sitemap | Discovery/parse/bounds; sampled numerator/denominator; partial/N/A | | NOT TESTED |
| Scoring | Independent arithmetic, zero/null/N/A/unknown, completeness | | NOT TESTED |
| Evidence/filter | All filters, expand data, show more if enough rows | | NOT TESTED |
| Exports | JSON/CSV match saved evidence, no generation | | NOT TESTED |
| History/fresh audit | Reopen versus new ID; pagination only if enough saved rows | | NOT TESTED |
| Cancellation | Disposable queued/running job stops, partial data retained | | NOT TESTED |
| Deletion | Wrong confirmation does nothing; DELETE removes disposable ID | | NOT TESTED |
| Responsive/accessibility | Desktop/mobile, keyboard, labels, focus, overflow | | NOT TESTED |
| API validation | 400/422 examples and correlation/error fields | | NOT TESTED |
| API security | 401 no session, 403 no CSRF, 404 other owner's audit | | NOT TESTED |
| Idempotency | Same key/body same ID; different body 409 | | NOT TESTED |
| Capacity | Submission throttle; isolated global queue/worker tests | | NOT TESTED |
| Gemini | Saved or fresh grounded actions; measurement preserved | | NOT TESTED |
| AI usage/cache | Count before/after views/exports/cache reuse; version consistency | | NOT TESTED |
| AI failures | Disabled/quota/provider/invalid output via appropriate fixture/config | | NOT TESTED |
| Roles/admin | Member restricted; admin sees actual queue/usage without keys | | NOT TESTED |
| Durability | Report/session survive restart; fixture lease/fencing tests | | NOT TESTED |
| Network safety | Private input rejected; proxy/sandbox checks; remaining gaps | | NOT TESTED |
| Operations | Logs, liveness/readiness, separate backup/restore | | NOT TESTED |
| Automated edge cases | Commands, Surefire/Failsafe counts, failures/skips | | NOT TESTED |

For each discrepancy, record expected versus actual and compare timestamp, configuration, scope and metric/scoring version. Do not report a historical live score as a promise of the same score today.
