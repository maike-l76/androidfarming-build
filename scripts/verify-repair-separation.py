#!/usr/bin/env python3
"""Regression guards for Accounts/Pages view attachment and Repair-list separation."""

from pathlib import Path
import re

main = Path("app/src/main/java/app/androidfarming/MainActivity.java").read_text(encoding="utf-8")


def method_body(source: str, signature: str) -> str:
    start = source.find(signature)
    if start < 0:
        raise SystemExit("FAILED: missing method " + signature)
    open_brace = source.find("{", start)
    if open_brace < 0:
        raise SystemExit("FAILED: missing method body " + signature)
    depth = 0
    in_string = False
    escaped = False
    for pos in range(open_brace, len(source)):
        ch = source[pos]
        if in_string:
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                in_string = False
            continue
        if ch == '"':
            in_string = True
        elif ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                return source[open_brace + 1:pos]
    raise SystemExit("FAILED: unterminated method " + signature)


# Regression guard for the previously confirmed blank screen: content must be a root child.
build_ui = method_body(main, "private View buildUi()")
if "root.addView(screen, new FrameLayout.LayoutParams(-1, -1));" not in build_ui:
    raise SystemExit("FAILED: MainActivity header/list screen is not attached to the root")
if "root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));" not in build_ui:
    raise SystemExit("FAILED: MainActivity bottom bar is not attached to the root")

# Accounts Repair must render parent Account records only, never child Page records.
account_repair = method_body(main, "private List<View> buildAccountRepair(")
if "for (final Account account : repairAccounts)" not in account_repair:
    raise SystemExit("FAILED: Accounts Repair must iterate the deduplicated account list")
if "buildCard(account, all)" not in account_repair:
    raise SystemExit("FAILED: Accounts Repair must render the affected account card")
if re.search(r"buildCard\s*\(\s*page\s*,", account_repair):
    raise SystemExit("FAILED: Accounts Repair must not render Page cards")

# Pages Repair must render Page records only and must not include parent Account cards.
page_repair = method_body(main, "private List<View> buildPageRepair(")
if "for (Account page : brokenPages)" not in page_repair:
    raise SystemExit("FAILED: Pages Repair must iterate page records")
if "if (page.isPage())" not in page_repair or "buildCard(page, all)" not in page_repair:
    raise SystemExit("FAILED: Pages Repair must render saved Page cards only")
if re.search(r"buildCard\s*\(\s*account\s*,", page_repair):
    raise SystemExit("FAILED: Pages Repair must not render Account cards")

render = method_body(main, "private void renderContent()")
required = [
    "List<Account> repairAccounts = accountsNeedingRepair(all);",
    "segmentBar(normal.size(), safe.size(), disabled.size(), servers.size(),",
    "repairAccounts.size()",
    "buildAccountRepair(all, repairAccounts)",
    "repairBar(broken.size())",
    "buildPageRepair(all, broken)",
]
for token in required:
    if token not in render:
        raise SystemExit("FAILED: missing Repair wiring: " + token)
if "buildRepair(" in main:
    raise SystemExit("FAILED: legacy mixed Account/Page Repair renderer is still present")

print("Accounts/Pages root attachment and account-only/page-only Repair regression checks passed.")
