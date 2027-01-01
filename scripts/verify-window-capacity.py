#!/usr/bin/env python3
"""Regression guard for exact, user-selected run-window concurrency."""

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "app/src/main/java/app/androidfarming"
popups = (JAVA / "Popups.java").read_text(encoding="utf-8")
order = (JAVA / "OrderPanelView.java").read_text(encoding="utf-8")
desktop = (JAVA / "DesktopActivity.java").read_text(encoding="utf-8")
account_web = (JAVA / "AccountWebActivity.java").read_text(encoding="utf-8")
workflow = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")
gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")

# Keep the legacy floating-service safety policy, but do not use it as a hard limit
# for the newer embedded DesktopActivity run windows.
assert "static final int SLOTS = 20;" in popups
assert "Math.min(screenLimit, Math.min(byRam, byAvailable))" in popups
assert "static final int MAX_RUN_WINDOWS = Popups.SLOTS;" in desktop
assert "return DesktopActivity.MAX_RUN_WINDOWS;" in order

# Run frames must use Facebook's desktop DOM and desktop Chrome identity so the
# existing Auto Clicker can locate and verify the desktop Follow control.
assert "this.desktopPage = true;" in account_web
assert "Links.forMode(rawUrl, this.desktopPage)" in account_web
assert "settings.setUseWideViewPort(true);" in account_web
assert "settings.setLoadWithOverviewMode(true);" in account_web
assert "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36" in account_web
assert "Chrome/\" + chromeVersion + \" Safari/537.36\"" in account_web
assert "settings.setLoadsImagesAutomatically(true);" in account_web
assert "settings.setBlockNetworkImage(false);" in account_web
assert "settings.setBlockNetworkLoads(false);" in account_web
assert "settings.setCacheMode(WebSettings.LOAD_DEFAULT);" in account_web
assert "cookieManager.setAcceptThirdPartyCookies(this.web, true);" in account_web
assert "this.web.setWebChromeClient(new WebChromeClient()" in account_web
assert "request.isForMainFrame()" in account_web
assert "if (this.networkRetries >= 3)" in account_web
assert "readyPollDelayMs = Math.min(1500L" in account_web
assert "if (this.polling || this.gone || this.finished)" in account_web
assert "private boolean mainFrameError;" in account_web
assert "if (!AccountWebActivity.this.mainFrameError)" in account_web
assert "AccountWebActivity.this.mainFrameError = true;" in account_web
assert "AccountWebActivity.this.finished" in account_web
assert "DesktopActivity.updateRunWindowLoadState" in account_web
assert "static void updateRunWindowLoadState" in desktop
assert "win.runLoadState = state;" in desktop

# The entered count is allowed up to the explicit app limit; device RAM is warning-only.
assert "int maxSupportedWindows = simultaneousLimit();" in order
assert "boolean withinDeviceLimit = windowValue >= 1 && windowValue <= maxSupportedWindows;" in order
assert "windowValue > recommendedWindows" in order
assert "windowCountValue > maxSupported" in order
assert "windowCountValue > deviceLimit" not in order
assert "windowValue <= deviceLimit" not in order

# Available page counts must match the pages the run scheduler can actually use.
assert "a.signedIn() && !a.flagged" in order
assert "!AccountStore.lockedOut(all, a)" in order
assert "!MainActivity.pageUnderDisabled(all, a)" in order

# The workspace reserves the requested number of frames and starts all free slots concurrently.
assert "this.runAtOnce = Math.max(1, atOnce);" in desktop
assert "createRunSlots(this.runAtOnce);" in desktop
assert "int free = this.runAtOnce - runWindowCount() - this.opening;" in desktop
assert "while (free > 0 && !this.runQueue.isEmpty())" in desktop
assert "case 1: return 220L;" in desktop
assert "case 3: return 50L;" in desktop

assert "gradle assembleRelease --stacktrace" in workflow
assert "release_ready" in workflow and "app-release-unsigned.apk" in workflow
# Release numbers only move forward: this change needs at least 1.10.438 / versionCode 476.
_code = re.search(r"versionCode\s+(\d+)", gradle)
_name = re.search(r"versionName\s+'(\d+)\.(\d+)\.(\d+)'", gradle)
assert _code and int(_code.group(1)) >= 476, "versionCode must be at least 476"
assert _name and tuple(map(int, _name.groups())) >= (1, 10, 438), "versionName must be at least 1.10.438"

print("Exact user-selected window count, eligible-page filtering and faster concurrent startup checks passed.")
