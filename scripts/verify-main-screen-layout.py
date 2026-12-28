#!/usr/bin/env python3
"""Static regression guard for the MainActivity view hierarchy and in-app updater."""
from pathlib import Path

main = Path("app/src/main/java/app/androidfarming/MainActivity.java").read_text(encoding="utf-8")
order = Path("app/src/main/java/app/androidfarming/OrderPageActivity.java").read_text(encoding="utf-8")

start = main.index("private View buildUi()")
end = main.index("protected void onNewIntent", start)
build_ui = main[start:end]

required = {
    "MainActivity screen must be attached to the Activity root": "root.addView(screen, new FrameLayout.LayoutParams(-1, -1));",
    "MainActivity bottom action bar must remain attached": "root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));",
    "MainActivity drawer overlay must be built": "buildNavigationDrawer(root);",
    "Header update indicator must be attached": "header.addView(this.headerUpdateChip",
}
for label, token in required.items():
    if token not in build_ui:
        raise SystemExit("FAILED: " + label)

if "this.headerUpdateChip.setOnClickListener(v -> AppUpdate.offer(MainActivity.this, found))" not in main:
    raise SystemExit("FAILED: Accounts/Pages header update indicator must open the installer offer")
if "versionChip.setOnClickListener(v -> checkForUpdateFromChip())" not in order:
    raise SystemExit("FAILED: Order Page update indicator must allow a manual retry/check")
if "AppUpdate.offer(OrderPageActivity.this, found)" not in order:
    raise SystemExit("FAILED: Order Page update indicator must offer the verified update")

print("Main screen hierarchy and clickable in-app update regression checks passed.")
