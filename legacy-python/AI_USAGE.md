# AI usage and ownership

Codex generated and edited Python, HTML/CSS/JavaScript, tests, Compose files, and
documentation, and ran local tools. Official documentation was checked for HTTP
transports, PostgreSQL locks, Gemini structured outputs/quotas, Lighthouse, browser
sandboxing, and performance interpretation. No subagents were used. Gemini has not
been called with a real owner key. Mocked provider tests establish adapter behavior
only. No report measurements or scores were assigned by a model.

Actual mistakes in this build:

- Codex initially set Referrer-Policy to no-referrer alongside strict Origin checks.
  Real browser sign-in returned “origin denied” although API tests passed. The
  screenshot exposed the failure; same-origin referrer policy fixed sign-in.
- Codex blocked the entire IPv4-mapped IPv6 range in Squid. The egress probe then
  rejected example.com alongside private targets because Squid represents IPv4
  addresses in mapped form. The blanket rule was removed and private/mapped
  destinations were retested using the IPv4 rules.
- The first mock HTTP responses were already consumed, so aiter_raw raised
  StreamConsumed. Tests now supply explicit streaming bodies matching the real
  transport. No network failures were converted into successful empty reports.

Owner independent work: **pending**. Without using AI, run one metadata boundary
test, change a title from 29 to 30 characters, predict the result, and explain the
group score with pencil-and-paper arithmetic. Record the command, observed result,
and your own explanation before claiming independent verification. Nothing here
claims the owner wrote, discovered, understood, or demonstrated generated work.

With one more day: run the owner-key provider check, expand cross-target browser
egress/budget regression tests, review keyboard/screen-reader behavior with a person,
and simplify anything the owner cannot confidently explain or modify.
