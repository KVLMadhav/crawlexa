"use strict";
const csrf = document.querySelector('meta[name="csrf-token"]')?.content || "";
const message = document.querySelector("#action-message");
async function mutation(path, method = "POST", body, key) {
  const headers = {"X-CSRF-Token": csrf};
  if (body) headers["Content-Type"] = "application/json";
  if (key) headers["Idempotency-Key"] = key;
  const response = await fetch(path, {method, headers, body: body ? JSON.stringify(body) : undefined});
  const result = await response.json();
  if (!response.ok) {
    if (response.status === 401) location.assign("/login");
    throw new Error(result.error?.message || "We could not complete this request. Please try again.");
  }
  return result;
}
document.querySelector("#logout")?.addEventListener("click", async () => {
  try { await mutation("/logout"); location.assign("/login"); } catch (error) { if (message) message.textContent = error.message; }
});
const form = document.querySelector("#audit-form");
form?.addEventListener("submit", async event => {
  event.preventDefault();
  const button = document.querySelector("#submit-audit");
  const notice = document.querySelector("#form-message");
  const url = document.querySelector("#url").value.trim();
  const exclusions = document.querySelector("#exclusions").value.split(",").map(v => v.trim()).filter(Boolean);
  const body = {url, exclusions};
  const signature = JSON.stringify(body);
  let pending;
  try { pending = JSON.parse(sessionStorage.getItem("signal-pending") || "null"); } catch { pending = null; }
  if (!pending || pending.signature !== signature) {
    pending = {signature, key: crypto.randomUUID()};
    sessionStorage.setItem("signal-pending", JSON.stringify(pending));
  }
  button.disabled = true; notice.textContent = "Saving your audit…";
  try {
    const audit = await mutation("/api/v1/audits", "POST", body, pending.key);
    sessionStorage.removeItem("signal-pending");
    location.assign(`/audits/${audit.id}`);
  } catch (error) { notice.textContent = error.message; button.disabled = false; }
});
document.querySelectorAll("[data-cancel],[data-recommend],[data-delete]").forEach(button => {
  button.addEventListener("click", async () => {
    if (button.dataset.delete && document.querySelector("#delete-confirm").value !== "DELETE") {
      message.textContent = "Type DELETE in the confirmation field before removing this report.";
      document.querySelector("#delete-confirm").focus(); return;
    }
    button.disabled = true;
    try {
      const id = button.dataset.cancel || button.dataset.recommend || button.dataset.delete;
      const action = button.dataset.cancel ? "/cancel" : button.dataset.recommend ? "/recommendations" : "";
      await mutation(`/api/v1/audits/${id}${action}`, button.dataset.delete ? "DELETE" : "POST");
      if (button.dataset.delete) location.assign("/");
      else if (button.dataset.cancel) message.textContent = "Cancellation requested. The current bounded check will finish first.";
      else { message.textContent = "Advice requested. Refresh this saved report shortly to see the outcome."; }
    } catch (error) { message.textContent = error.message; button.disabled = false; }
  });
});
document.querySelectorAll(".show-checks").forEach(button => button.addEventListener("click", () => {
  button.previousElementSibling.classList.add("expanded"); button.remove();
}));
const progress = document.querySelector("[data-poll]");
if (progress) {
  let delay = 2000, failures = 0;
  async function poll() {
    if (document.hidden) { setTimeout(poll, 10000); return; }
    try {
      const response = await fetch(`/api/v1/audits/${progress.dataset.poll}`);
      if (response.status === 401) { location.assign("/login"); return; }
      if (!response.ok) throw new Error("Report temporarily unavailable");
      const audit = await response.json();
      if (!["queued", "running"].includes(audit.status)) { location.reload(); return; }
      document.querySelector("#progress-phase").textContent = audit.phase;
      document.querySelector("#progress-count").textContent = `${audit.report.scope?.parsed_pages || 0} HTML pages inspected. ${failures ? "Connection restored." : ""}`;
      document.querySelector("#audit-status").textContent = audit.status;
      failures = 0; delay = Math.min(10000, delay + 500);
    } catch {
      failures++; delay = Math.min(30000, delay * 2);
      document.querySelector("#progress-count").textContent = "Connection interrupted. Your audit is saved; we’ll reconnect automatically.";
    }
    setTimeout(poll, delay);
  }
  setTimeout(poll, delay);
}
