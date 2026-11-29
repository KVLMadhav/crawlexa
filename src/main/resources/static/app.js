"use strict";
const $ = (id) => document.getElementById(id);
const node = (tag, cls, text) => {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text !== undefined) e.textContent = text;
  return e;
};
const badge = (text) =>
  node("span", "status " + text, text.replaceAll("_", " "));
const fmt = (value) =>
  value === null || value === undefined ? "—" : Math.round(value * 10) / 10;
const utc = (value) =>
  new Date(value).toISOString().replace("T", " ").slice(0, 19) + " UTC";
async function api(url, options = {}) {
  const headers = { "Content-Type": "application/json", ...options.headers };
  const token = document.querySelector('meta[name="csrf-token"]');
  const name = document.querySelector('meta[name="csrf-header"]');
  if (token && name) headers[name.content] = token.content;
  const r = await fetch(url, {
    credentials: "same-origin",
    ...options,
    headers,
  });
  if (r.status === 401 || r.redirected) {
    throw new Error("Your session has expired. Sign in again to continue.");
  }
  if (r.status === 204) return null;
  let data;
  try {
    data = await r.json();
  } catch {
    throw new Error(
      "The server could not return a usable response. Your saved work is retained.",
    );
  }
  if (!r.ok)
    throw new Error(
      (data.message || "The request could not be completed.") +
        (data.correlationId ? " Reference: " + data.correlationId : ""),
    );
  return data;
}
function submission(body) {
  let stored;
  try {
    stored = JSON.parse(sessionStorage.getItem("signal-submission"));
  } catch {}
  const text = JSON.stringify(body);
  if (!stored || stored.body !== text) {
    stored = { body: text, key: crypto.randomUUID() };
    sessionStorage.setItem("signal-submission", JSON.stringify(stored));
  }
  return stored;
}
if ($("audit-form")) {
  $("audit-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = $("submit-audit");
    button.disabled = true;
    $("form-message").textContent = "Saving your audit…";
    const body = {
      url: $("url").value.trim(),
      exclusions: $("exclusions")
        .value.split(",")
        .map((x) => x.trim())
        .filter(Boolean),
    };
    const record = submission(body);
    try {
      const data = await api("/api/v1/audits", {
        method: "POST",
        headers: { "Idempotency-Key": record.key },
        body: record.body,
      });
      sessionStorage.removeItem("signal-submission");
      location.assign("/audits/" + data.id);
    } catch (error) {
      $("form-message").textContent = error.message;
      button.disabled = false;
    }
  });
  let page = 0;
  async function history() {
    try {
      const data = await api("/api/v1/audits?page=" + page);
      const container = $("history");
      container.replaceChildren();
      if (!data.length) {
        const empty = node("div", "empty-state");
        empty.append(
          node("span", "empty-icon", "◎"),
          node("h3", null, "Your first report starts here."),
          node(
            "p",
            "muted",
            "Enter a website above. Your saved audits will appear in this space.",
          ),
        );
        container.append(empty);
      } else {
        const list = node("div", "audit-list");
        for (const a of data) {
          const row = node("a", "audit-row");
          row.href = "/audits/" + a.id;
          const host = new URL(a.url).host;
          row.append(
            node("div", "site-avatar", host.slice(0, 1).toUpperCase()),
          );
          const site = node("div", "audit-site");
          site.append(
            node("strong", null, host),
            node("span", "small muted break", a.url),
          );
          row.append(site, badge(a.status));
          const score = node("div", "history-score");
          score.append(
            node("strong", null, fmt(a.extended?.value)),
            node(
              "span",
              "small muted",
              a.extended?.provisional ? "Provisional" : "Extended",
            ),
          );
          row.append(score, node("time", "small muted", utc(a.createdAt)));
          list.append(row);
        }
        container.append(list);
      }
      $("previous").hidden = page === 0;
      $("next").hidden = data.length < 20;
    } catch (e) {
      $("history").replaceChildren(node("p", "notice error", e.message));
    }
  }
  $("previous").onclick = () => {
    page = Math.max(0, page - 1);
    history();
  };
  $("next").onclick = () => {
    page++;
    history();
  };
  history();
}
if ($("main")?.dataset.auditId) {
  const id = $("main").dataset.auditId;
  let current,
    lastUpdate,
    delay = 2000,
    polling;
  const error = (e) => {
    $("report-error").hidden = false;
    $("report-error").textContent = e.message;
  };
  function scoreCard(title, score) {
    const panel = node("section", "panel score-panel");
    const number = node("div", "score", fmt(score.value));
    number.append(node("small", null, "/ 100"));
    const info = node("div");
    info.append(
      node("p", "eyebrow", title),
      node(
        "p",
        "score-label",
        score.provisional ? "Provisional score" : "Measured score",
      ),
      node(
        "p",
        "small muted",
        score.measuredGroups +
          " / " +
          score.eligibleGroups +
          " groups measured",
      ),
      node(
        "p",
        "small muted",
        Math.round(score.completeness * 100) + "% check completeness",
      ),
    );
    panel.append(number, info);
    return panel;
  }
  function checks() {
    if (!current?.report) return;
    const container = $("metrics");
    const open = new Set(
      [...container.querySelectorAll("details.metric[open]")].map(
        (e) => e.dataset.group,
      ),
    );
    container.replaceChildren();
    const filter = $("finding-filter").value;
    for (const metric of current.report.metrics) {
      const detail = node("details", "metric");
      detail.id = "metric-" + metric.group;
      detail.dataset.group = String(metric.group);
      detail.open = open.has(String(metric.group));
      const summary = node("summary");
      const title = node("span", "metric-summary");
      title.append(
        node("strong", null, metric.name),
        node(
          "small",
          null,
          (metric.group <= 5 ? "Assignment core" : "Extended view") +
            " · " +
            metric.fail +
            " need attention · " +
            metric.unknown +
            " unverified",
        ),
      );
      const score = node("span", "metric-score", fmt(metric.score));
      score.append(
        node(
          "small",
          null,
          metric.score === null ? "No scored checks" : "Measured checks",
        ),
      );
      summary.append(
        node("span", "metric-number", metric.group),
        title,
        score,
        node("span", "expand", "+"),
      );
      const body = node("div", "metric-body");
      const all = current.report.checks.filter(
        (c) =>
          c.group === metric.group && (filter === "ALL" || c.status === filter),
      );
      const count = node(
        "p",
        "small muted",
        all.length +
          " matching checks · " +
          metric.pass +
          " pass · " +
          metric.fail +
          " fail · " +
          metric.advisory +
          " advisory · " +
          metric.na +
          " N/A",
      );
      body.append(count);
      let displayed = 0;
      function more() {
        const slice = all.slice(displayed, displayed + 25);
        for (const check of slice) {
          const item = node("article", "check");
          item.id = check.id;
          const heading = node("div", "check-heading");
          heading.append(
            badge(check.status),
            node("strong", null, check.message),
          );
          item.append(heading);
          if (check.url) item.append(node("p", "muted break", check.url));
          const evidence = node("details");
          evidence.append(
            node("summary", null, "Inspect evidence · " + check.id),
            node("pre", null, JSON.stringify(check.evidence, null, 2)),
          );
          item.append(evidence);
          body.append(item);
        }
        displayed += slice.length;
      }
      more();
      if (displayed < all.length) {
        const button = node("button", "secondary", "Show more checks");
        button.onclick = () => {
          button.remove();
          more();
          if (displayed < all.length) body.append(button);
        };
        body.append(button);
      }
      if (!all.length)
        body.append(node("p", "muted", "No checks match this filter."));
      detail.append(summary, body);
      container.append(detail);
    }
  }
  function actions() {
    const data = current;
    const list = $("action-list");
    list.replaceChildren();
    $("ai-status").textContent =
      "Gemini: " +
      data.aiStatus.replaceAll("_", " ") +
      ". One compact generation uses stored findings; viewing or exporting this report makes no AI calls.";
    const button = $("recommend");
    button.disabled =
      ["QUEUED", "RUNNING"].includes(data.status) ||
      ["QUEUED", "RUNNING", "UNCERTAIN"].includes(data.aiStatus) ||
      Boolean(data.advice);
    button.textContent = ["READY", "CACHED"].includes(data.aiStatus)
      ? "Gemini advice saved"
      : "Generate Gemini advice";
    if (data.advice) {
      for (const action of data.advice.actions) {
        const item = node("article", "action-item");
        item.append(
          node("span", "tag", "Priority " + action.priority),
          node("h3", null, action.title),
          node("p", "muted", action.why),
          node("p", null, action.nextStep),
        );
        for (const ref of action.findingIds) {
          const link = node("a", null, "View evidence " + ref);
          link.href = "#" + ref;
          link.onclick = () => {
            const finding = $(ref);
            if (finding) finding.closest("details.metric").open = true;
          };
          item.append(link);
        }
        list.append(item);
      }
    } else if (data.report) {
      const issues = data.report.checks
        .filter((c) => c.status === "FAIL")
        .sort(
          (a, b) =>
            (a.severity === "HIGH" ? 0 : 1) - (b.severity === "HIGH" ? 0 : 1),
        );
      const unique = new Map();
      for (const issue of issues)
        if (!unique.has(issue.group)) unique.set(issue.group, issue);
      if (!unique.size)
        list.append(
          node(
            "p",
            "muted",
            "No confirmed failing checks in this sample. Review unverified checks before drawing conclusions.",
          ),
        );
      for (const issue of [...unique.values()].slice(0, 5)) {
        const item = node("article", "action-item");
        item.append(
          node("span", "tag", issue.severity + " · Measured finding"),
          node("h3", null, issue.message),
          node("p", "muted break", issue.url),
        );
        const link = node("a", null, "Inspect the evidence");
        link.href = "#metric-" + issue.group;
        link.onclick = () => {
          $("metric-" + issue.group).open = true;
        };
        item.append(link);
        list.append(item);
      }
      list.prepend(
        node(
          "p",
          "small muted",
          "Code-selected findings, not Gemini-generated advice.",
        ),
      );
    }
  }
  async function refresh() {
    clearTimeout(polling);
    try {
      const data = await api("/api/v1/audits/" + id);
      current = data;
      $("report-error").hidden = true;
      const active = ["QUEUED", "RUNNING"].includes(data.status);
      $("progress").hidden = !active;
      $("progress-title").textContent = data.stage;
      $("report-meta").replaceChildren(
        badge(data.status),
        node("span", null, " · " + utc(data.createdAt)),
      );
      if (data.updatedAt !== lastUpdate) {
        lastUpdate = data.updatedAt;
        if (data.report) {
          $("scores").replaceChildren(
            scoreCard("Core · groups 1–5", data.report.core),
            scoreCard("Extended · groups 1–8", data.report.extended),
          );
          checks();
          $("limitations").replaceChildren(
            ...data.report.limitations.map((text) => node("li", null, text)),
          );
        }
        actions();
      }
      if (active || ["QUEUED", "RUNNING"].includes(data.aiStatus)) {
        delay = Math.min(8000, delay + 500);
        polling = setTimeout(refresh, delay);
      }
    } catch (e) {
      error(e);
      $("report-error").append(
        node("span", null, " Reconnecting to saved work…"),
      );
      polling = setTimeout(refresh, 10000);
    }
  }
  $("finding-filter").onchange = checks;
  $("cancel-audit").onclick = async () => {
    try {
      await api("/api/v1/audits/" + id + "/cancel", { method: "POST" });
      await refresh();
    } catch (e) {
      error(e);
    }
  };
  $("recommend").onclick = async () => {
    try {
      $("recommend").disabled = true;
      await api("/api/v1/audits/" + id + "/recommendations", {
        method: "POST",
      });
      lastUpdate = null;
      await refresh();
    } catch (e) {
      error(e);
      $("recommend").disabled = false;
    }
  };
  $("fresh-audit").onclick = async () => {
    try {
      if (!current) return;
      const response = await api("/api/v1/audits", {
        method: "POST",
        headers: { "Idempotency-Key": crypto.randomUUID() },
        body: JSON.stringify({ url: current.url, exclusions: [] }),
      });
      location.assign("/audits/" + response.id);
    } catch (e) {
      error(e);
    }
  };
  $("delete-audit").onclick = async () => {
    if ($("delete-confirm").value !== "DELETE") {
      error(new Error("Type DELETE to confirm removal."));
      return;
    }
    try {
      await api("/api/v1/audits/" + id, { method: "DELETE" });
      location.assign("/");
    } catch (e) {
      error(e);
    }
  };
  refresh();
}
