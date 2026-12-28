#!/usr/bin/env python3
"""Static regression checks for orientation-stable screen launches and mode-specific animations."""

from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path("app/src/main")
ANDROID = "{http://schemas.android.com/apk/res/android}"

manifest_path = ROOT / "AndroidManifest.xml"
manifest = ET.parse(manifest_path).getroot()
activities = {
    node.attrib.get(ANDROID + "name"): node
    for node in manifest.findall(".//activity")
}

inherit = [
    "app.androidfarming.OnboardingActivity",
    "app.androidfarming.AccountCheckActivity",
    "app.androidfarming.HistoryActivity",
    "app.androidfarming.AppProfileActivity",
    "app.androidfarming.OrderPageActivity",
    "app.androidfarming.MainActivity",
    "app.androidfarming.authenticator.AuthenticatorActivity",
    "app.androidfarming.SettingsActivity",
]
for name in inherit:
    node = activities.get(name)
    if node is None:
        raise SystemExit("FAILED: missing Activity declaration: " + name)
    mode = node.attrib.get(ANDROID + "screenOrientation")
    if mode != "behind":
        raise SystemExit("FAILED: " + name + " must inherit the previous screen orientation (behind), got " + str(mode))

desktop = activities.get("app.androidfarming.DesktopActivity")
if desktop is None or desktop.attrib.get(ANDROID + "screenOrientation") != "sensorLandscape":
    raise SystemExit("FAILED: dedicated DesktopActivity must remain sensorLandscape")

splash = activities.get("app.androidfarming.SplashActivity")
if splash is None:
    raise SystemExit("FAILED: missing SplashActivity")
# Splash inherits the selected mode through BaseActivity's early onCreate orientation request.

base = Path("app/src/main/java/app/androidfarming/BaseActivity.java").read_text(encoding="utf-8")
follow = base.find("public static void followPhoneRotation")
on_create = base.find("public void onCreate(Bundle bundle)")
if follow < 0 or on_create < 0:
    raise SystemExit("FAILED: BaseActivity orientation handler missing")
create_body = base[on_create:base.find("protected void onStart()", on_create)]
if "followPhoneRotation(this);" not in create_body or create_body.find("followPhoneRotation(this);") > create_body.find("super.onCreate(bundle);"):
    raise SystemExit("FAILED: orientation must be requested before framework Activity onCreate/content creation")

start = base[base.find("public void startActivity(Intent intent)"):]
if "R.anim.nav_enter" not in start or "R.anim.nav_exit" not in start:
    raise SystemExit("FAILED: shared app screen opening transition missing")
if "intent.getComponent() != null" not in start or "getPackageName().equals(intent.getComponent().getPackageName())" not in start:
    raise SystemExit("FAILED: external Android/system activities must keep their native transitions")

resource_names = ["nav_enter.xml", "nav_exit.xml", "nav_pop_enter.xml", "nav_pop_exit.xml"]
for folder in ["anim", "anim-land"]:
    for name in resource_names:
        path = ROOT / "res" / folder / name
        if not path.is_file():
            raise SystemExit("FAILED: missing " + folder + "/" + name)
        try:
            ET.parse(path)
        except ET.ParseError as error:
            raise SystemExit("FAILED: invalid animation XML " + str(path) + ": " + str(error))

print("Orientation inheritance and Normal/Landscape navigation animation checks passed.")
