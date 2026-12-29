#!/usr/bin/env python3
"""Static regression checks for stable orientation inheritance and mode-specific transitions."""

from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path("app/src/main")
ANDROID = "{http://schemas.android.com/apk/res/android}"

manifest = ET.parse(ROOT / "AndroidManifest.xml").getroot()
activities = {
    node.attrib.get(ANDROID + "name"): node
    for node in manifest.findall(".//activity")
}

# The two durable root hosts apply the saved mode before drawing their first frame.
for name in ("app.androidfarming.OrderPageActivity", "app.androidfarming.MainActivity"):
    node = activities.get(name)
    if node is None or node.attrib.get(ANDROID + "screenOrientation") != "unspecified":
        raise SystemExit("FAILED: root orientation owner must be unspecified: " + name)

# Screens launched above either root must inherit its already-established orientation.
for name in (
    "app.androidfarming.OnboardingActivity",
    "app.androidfarming.AccountCheckActivity",
    "app.androidfarming.HistoryActivity",
    "app.androidfarming.AppProfileActivity",
    "app.androidfarming.authenticator.AuthenticatorActivity",
    "app.androidfarming.SettingsActivity",
):
    node = activities.get(name)
    if node is None:
        raise SystemExit("FAILED: missing Activity declaration: " + name)
    if node.attrib.get(ANDROID + "screenOrientation") != "behind":
        raise SystemExit("FAILED: child screen must inherit orientation (behind): " + name)

desktop = activities.get("app.androidfarming.DesktopActivity")
if desktop is None or desktop.attrib.get(ANDROID + "screenOrientation") != "sensorLandscape":
    raise SystemExit("FAILED: dedicated run workspace must remain sensorLandscape")

splash = activities.get("app.androidfarming.SplashActivity")
if splash is None or splash.attrib.get(ANDROID + "screenOrientation") != "unspecified":
    raise SystemExit("FAILED: launcher Splash must apply the saved mode from BaseActivity")

base = (ROOT / "java/app/androidfarming/BaseActivity.java").read_text(encoding="utf-8")
main = (ROOT / "java/app/androidfarming/MainActivity.java").read_text(encoding="utf-8")
order = (ROOT / "java/app/androidfarming/OrderPageActivity.java").read_text(encoding="utf-8")
settings = (ROOT / "java/app/androidfarming/SettingsActivity.java").read_text(encoding="utf-8")
navigation = (ROOT / "java/app/androidfarming/Navigation.java").read_text(encoding="utf-8")

# A manifest-behind child must not issue a second portrait/landscape request in onCreate/onResume.
follow_start = base.find("public static void followPhoneRotation")
follow_end = base.find("protected boolean holdLoading()", follow_start)
if follow_start < 0 or follow_end < 0:
    raise SystemExit("FAILED: BaseActivity.followPhoneRotation is missing")
follow_body = base[follow_start:follow_end]
if "SCREEN_ORIENTATION_BEHIND" not in follow_body:
    raise SystemExit("FAILED: BaseActivity must skip orientation requests for behind screens")
if follow_body.find("SCREEN_ORIENTATION_BEHIND") > follow_body.find("applyDisplayMode(activity"):
    raise SystemExit("FAILED: behind check must happen before applying display orientation")

if "public static void changeDisplayMode(Activity activity, boolean landscape)" not in base:
    raise SystemExit("FAILED: shared display-mode change coordinator is missing")
for name, source in (("MainActivity", main), ("SettingsActivity", settings), ("Navigation", navigation)):
    if "BaseActivity.changeDisplayMode(" not in source:
        raise SystemExit("FAILED: " + name + " must use the shared display-mode coordinator")

# The root hosts must lock the saved orientation before calling Activity.onCreate.
for name, source in (("MainActivity", main), ("OrderPageActivity", order)):
    pos = source.find("public void onCreate(Bundle")
    if pos < 0:
        raise SystemExit("FAILED: missing onCreate in " + name)
    body = source[pos:pos + 1400]
    if "followPhoneRotation(this);" not in body or body.find("followPhoneRotation(this);") > body.find("super.onCreate("):
        raise SystemExit("FAILED: " + name + " must apply the saved orientation before super.onCreate")

# Android resolves res/anim-land automatically when the current display configuration is Landscape.
for folder in ("anim", "anim-land"):
    for name in ("nav_enter.xml", "nav_exit.xml", "nav_pop_enter.xml", "nav_pop_exit.xml"):
        path = ROOT / "res" / folder / name
        if not path.is_file():
            raise SystemExit("FAILED: missing orientation-qualified animation " + folder + "/" + name)
        try:
            ET.parse(path)
        except ET.ParseError as error:
            raise SystemExit("FAILED: invalid animation XML " + str(path) + ": " + str(error))

if "R.anim.nav_enter" not in base or "R.anim.nav_pop_enter" not in base:
    raise SystemExit("FAILED: BaseActivity must use resource-qualified shared enter/return transitions")

print("Orientation ownership, child inheritance, mode switching and Normal/Landscape transition checks passed.")
