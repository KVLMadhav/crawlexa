"""Browser QA against the real local web app, using generated local-only credentials."""

import json
from pathlib import Path

from playwright.sync_api import sync_playwright

out = Path("D:/ChatGPT/AI-Marketing/reports/screenshots")
out.mkdir(parents=True, exist_ok=True)
credentials = json.loads(Path("D:/Codex-temp/ai-marketing/local-access.json").read_text())
results = []
with sync_playwright() as pw:
    browser = pw.chromium.launch()
    page = browser.new_page(viewport={"width": 1440, "height": 1100}, reduced_motion="reduce")
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.goto("http://localhost:8095/login")
    page.locator("#email").fill(credentials["email"])
    page.locator("#password").fill(credentials["password"])
    page.get_by_role("button", name="Sign in", exact=True).click()
    page.screenshot(path=str(out / "signin-outcome.png"), full_page=True)
    print("Sign-in outcome URL:", page.url, "title:", page.title(), flush=True)
    page.wait_for_url("http://localhost:8095/")
    page.screenshot(path=str(out / "desktop-home.png"), full_page=True)
    page.keyboard.press("Tab")
    assert page.evaluate("document.activeElement.tagName") in {"A", "BUTTON", "INPUT", "SUMMARY"}
    page.locator("h1").click()
    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
    page.locator(".audit-row").first.click()
    page.locator(".metric").first.locator("summary").first.click()
    page.screenshot(path=str(out / "desktop-report.png"), full_page=True)
    assert "Provisional" in page.content()
    assert page.locator(".metric").count() == 8
    for width, label in [(390, "mobile"), (768, "tablet")]:
        page.set_viewport_size({"width": width, "height": 844})
        assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), label
        page.screenshot(path=str(out / f"{label}-report.png"), full_page=True)
        page.goto("http://localhost:8095/")
        assert page.locator("#submit-audit").is_visible()
        assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), label
        page.screenshot(path=str(out / f"{label}-home.png"), full_page=True)
        page.locator(".audit-row").first.click()
    page.goto("http://localhost:8095/admin")
    assert "Workspace health" in page.content()
    assert credentials["password"] not in page.content()
    assert not errors, errors
    browser.close()
print(
    "UI review passed: desktop, tablet, mobile; no horizontal page overflow; no JavaScript errors."
)
