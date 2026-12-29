#!/usr/bin/env python3
"""Static regression checks for orientation inheritance and mode-specific transitions."""

from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path("app/src/main")
manifest = ET.parse(root / "AndroidManifest.xml").getroot()
ns = "{http://schemas.android.com/apk/res/android}"

activities = {}
for node in manifest.findall("./application/activity"):
    name = node.attrib.get(ns + "name")
    if name:
        activities[name] = node.attrib.get(ns + "screenOrientation")

# The root app hosts explicitly own the saved mode; every child screen inherits it.
expected = {
    "app.androidfarming.OrderPageActivity": "unspecified",
    "app.androidfarming.MainActivity": "unspecified",
    "app.androidfarming.SettingsActivity": "behind",
    "app.androidfarming.HistoryActivity": "behind",
    "app.androidfarming.AccountCheckActivity": "behind",
    "app.androidfarming.AppProfileActivity": "behind",
    "app.androidfarming.authenticator.AuthenticatorActivity": "behind",
}
for activity, orientation in expected.items():
    if activities.get(activity) != orientation:
        raise SystemExit(
            f"FAILED: {activity} must use screenOrientation={orientation}; "
            f"found {activities.get(activity)!r}"
        )

if activities.get("app.androidfarming.DesktopActivity") != "sensorLandscape":
    raise SystemExit("FAILED: dedicated floating-window DesktopActivity must stay sensorLandscape")

base = (root / "java/app/androidfarming/BaseActivity.java").read_text(encoding="utf-8")
main = (root / "java/app/androidfarming/MainActivity.java").read_text(encoding="utf-8")
settings = (root / "java/app/androidfarming/SettingsActivity.java").read_text(encoding="utf-8")
navigation = (root / "java/app/androidfarming/Navigation.java").read_text(encoding="utf-8")

if "SCREEN_ORIENTATION_BEHIND" not in base:
    raise SystemExit("FAILED: BaseActivity must not re-request orientation for child screens")
if "public static void changeDisplayMode(Activity activity, boolean landscape)" not in base:
    raise SystemExit("FAILED: common explicit mode-change coordinator is missing")
for name, source in (("MainActivity", main), ("SettingsActivity", settings), ("Navigation", navigation)):
    if "BaseActivity.changeDisplayMode(" not in source:
        raise SystemExit(f"FAILED: {name} must use the common mode-change coordinator")

# Landscape navigation must not use the portrait left/right translate animations.
transition_checks = {
    "landscape_nav_enter.xml": ("alpha", "translate", "fromYDelta"),
    "landscape_nav_exit.xml": ("alpha", "translate", "fromYDelta"),
    "landscape_nav_pop_enter.xml": ("alpha", "translate", "fromYDelta"),
    "landscape_nav_pop_exit.xml": ("alpha", "translate", "fromYDelta"),
}
for filename, required in transition_checks.items():
    path = root / "res/anim" / filename
    if not path.exists():
        raise SystemExit(f"FAILED: missing {filename}")
    text = path.read_text(encoding="utf-8")
    if any(token not in text for token in required):
        raise SystemExit(f"FAILED: {filename} must use fade + small vertical movement")
    ET.parse(path)

if "R.anim.landscape_nav_enter" not in base or "R.anim.landscape_nav_pop_enter" not in base:
    raise SystemExit("FAILED: BaseActivity does not select Landscape-specific transitions")
if "R.anim.nav_enter" not in base or "R.anim.nav_pop_enter" not in base:
    raise SystemExit("FAILED: Normal-mode transitions were removed")

# The normal and landscape mode controls must persist the new setting and apply it once.
for label, source in (("MainActivity", main), ("SettingsActivity", settings), ("Navigation", navigation)):
    if "BaseActivity.changeDisplayMode(" not in source:
        raise SystemExit(f"FAILED: missing mode change call in {label}")

print("Orientation inheritance, explicit mode switching, and portrait/landscape transition checks passed.")
