#!/usr/bin/env python3
"""Regression guard for the user-selected floating-window concurrency limit."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
popups = (ROOT / "app/src/main/java/app/androidfarming/Popups.java").read_text(encoding="utf-8")
order = (ROOT / "app/src/main/java/app/androidfarming/OrderPanelView.java").read_text(encoding="utf-8")
workflow = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")
gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")

assert "int screenLimit = 6;" in popups, "Phones must not be hard-capped at two windows."
assert "screenLimit = 8;" in popups, "Large displays should have a larger screen limit."
assert "Math.min(screenLimit, Math.min(byRam, byAvailable))" in popups, "Runtime capacity must stay memory-aware."
assert "screenLimit = Math.min(screenLimit, 2);" in popups, "Low-RAM devices must retain the safe cap."
assert "return Popups.capacity(host);" in order, "Order Page and scheduler must share one concurrency policy."
assert "windows = Math.min(Math.min(6, available), simultaneousLimit());" in order, "The default window count must be within the current device limit."
assert "boolean ready = validLink && pageValid && windowValid && withinDeviceLimit;" in order, "Counts beyond device capacity must not be advertised as runnable."
assert "windowCountValue > deviceLimit" in order, "Start must re-check available capacity."
assert "gradle assembleRelease --stacktrace" in workflow, "The workflow must compile the Release variant even without signing secrets."
assert "release_ready" in workflow and "app-release-unsigned.apk" in workflow, "Unsigned CI builds must still provide a diagnostic artifact."
assert "versionCode 473" in gradle and "versionName '1.10.435'" in gradle, "Version must be incremented for the functional fix."

print("Window concurrency policy, Order Page validation and unsigned CI build checks passed.")
