#!/usr/bin/env python3
"""Static architecture and repository-hygiene guards for Android Farming."""
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(".")
JAVA = ROOT / "app/src/main/java/app/androidfarming"
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
ANDROID = "{http://schemas.android.com/apk/res/android}"

def fail(message: str) -> None:
    raise SystemExit("FAILED: " + message)

main = (JAVA / "MainActivity.java").read_text(encoding="utf-8")
order = (JAVA / "OrderPageActivity.java").read_text(encoding="utf-8")
profile = (JAVA / "AppProfileActivity.java").read_text(encoding="utf-8")
desktop = (JAVA / "DesktopActivity.java").read_text(encoding="utf-8")
workflow = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")
updater = (JAVA / "update/AppUpdate.java").read_text(encoding="utf-8")
gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
ignore = (ROOT / ".gitignore").read_text(encoding="utf-8")

# Automatic update discovery belongs to the landing screen; manual update belongs to Profile.
if "AppUpdate" in main or "checkUpdateFromDrawer" in main or "refreshUpdateLabel" in main:
    fail("MainActivity still contains a second updater path")
if "AppUpdate.check(this, false," not in order:
    fail("Order Page must use the shared throttled automatic update check")
if "Check for updates" not in profile or "AppUpdate.check(this, true," not in profile:
    fail("App Profile must keep the manual forced update check")

# The unused legacy adapter must not return.
if (JAVA / "ModeSwitch.java").exists() or "ModeSwitch" in desktop:
    fail("obsolete ModeSwitch adapter remains in source")

# Slot shims are intentionally distinct Android components; verify both source and manifest entries.
manifest = ET.parse(MANIFEST).getroot()
activities = {e.attrib.get(ANDROID + "name"): e for e in manifest.findall(".//activity")}
services = {e.attrib.get(ANDROID + "name"): e for e in manifest.findall(".//service")}
for slot in range(1, 17):
    name = f"app.androidfarming.BrowserActivity{slot}"
    if not (JAVA / f"BrowserActivity{slot}.java").is_file() or name not in activities:
        fail("required BrowserActivity process slot missing: " + name)
for slot in range(1, 21):
    name = f"app.androidfarming.PopupService{slot}"
    if not (JAVA / f"PopupService{slot}.java").is_file() or name not in services:
        fail("required PopupService process slot missing: " + name)

# The cleanup must stay clean after developers and CI regenerate output.
for pattern in (".gradle/", "**/build/", "local.properties", "*.keystore", "*.jks"):
    if pattern not in ignore:
        fail(".gitignore is missing required pattern: " + pattern)
try:
    tracked = subprocess.check_output(
        ["git", "ls-files", ".gradle", "app/build", "local.properties"],
        text=True
    ).splitlines()
except (OSError, subprocess.CalledProcessError) as error:
    fail("could not inspect tracked generated files: " + str(error))
if tracked:
    fail("generated/local files remain tracked: " + ", ".join(tracked[:10]))

# No source or config references the removed mode helper.
for path in (ROOT / "app/src/main").rglob("*.java"):
    if "ModeSwitch" in path.read_text(encoding="utf-8", errors="replace"):
        fail("removed ModeSwitch referenced by " + str(path))

# The published update feed must be refreshed even when GitHub's raw-content CDN cached an older manifest.
if "version.txt?check=" not in updater or "con.setUseCaches(false)" not in updater:
    fail("manual update checks must bypass cached version.txt responses")
# Release numbers only move forward: the Auto Clicker fix shipped in 1.10.438 / versionCode 476.
_code = re.search(r"versionCode\s+(\d+)", gradle)
_name = re.search(r"versionName\s+'(\d+)\.(\d+)\.(\d+)'", gradle)
if not _code or int(_code.group(1)) < 476:
    fail("release versionCode must be at least 476 (desktop Auto Clicker fix)")
if not _name or tuple(map(int, _name.groups())) < (1, 10, 438):
    fail("release versionName must be at least 1.10.438 (desktop Auto Clicker fix)")

# Release signing always uses external secrets; an unsigned build is QA-only and must never reach dist.
if "RELEASE_KEYSTORE_BASE64: ${{ secrets.RELEASE_KEYSTORE_BASE64 }}" not in workflow:
    fail("release workflow must read the keystore from GitHub Actions secrets")
if "RELEASE_STORE_PASSWORD: ${{ secrets.RELEASE_STORE_PASSWORD }}" not in workflow:
    fail("release workflow must read the store password from GitHub Actions secrets")
if "app-release-unsigned.apk" not in workflow or "mode=unsigned" not in workflow:
    fail("missing-signing-key builds must be labelled unsigned for QA")
if "steps.signing.outputs.release_ready == 'true'" not in workflow:
    fail("only a verified signed build may be published to dist")
if "1fec2b8683c4e64fe48c5ee4bc901b1e2c0e1d3b" not in workflow:
    fail("release workflow must enforce the original app signing certificate")
if "Require the original release signer before production distribution" not in workflow:
    fail("main-branch update builds must stop when the original signer is unavailable")

print("Project cleanup, updater ownership, required process slots and signing-key policy passed.")
