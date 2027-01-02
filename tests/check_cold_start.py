#!/usr/bin/env python3
"""Guards cold-start performance fixes against regression.

Fails on:
- MainActivity calling scheduleProviderReconcile(..., immediate = true) without force=false
  (or missing scheduleLaunchReconcile) so every launch redoes a full Telephony pass
- MainActivity reconciling on resume before the messenger started (no contacts yet)
- Android backup or device transfer restoring a stale cache or import flag
- ensureBackgroundThread spawning an unbounded Thread instead of a bounded executor
- SplashActivity still present as a launcher hop
- a launcher entry that is not an icon of AppIcon.kt, opens something else than MainActivity, or is
  enabled next to another one (two icons on the home screen)
- Loading gate that waits on provider reconcile while Room is empty
- InboxRepository dropping the recent-window sync that runs when the dirty-check is clean
- baseline-prof.txt method rules that omit a (...) descriptor (breaks
  :app:expandReleaseArtProfileWildcards / profgen)

The inbox list queries' "no correlated subqueries" rule lives in tests/check_inbox_database.py,
which runs them against the shipped schema.

Host-only; no device. Run: python3 tests/check_cold_start.py
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP_KT = ROOT / "app/src/main/kotlin/com/afsh/messages"
MAIN = APP_KT / "activities/MainActivity.kt"
REPO = APP_KT / "helpers/InboxRepository.kt"
COMMONS_CONSTANTS = ROOT / "commons/src/main/kotlin/com/afsh/commons/helpers/Constants.kt"
SPLASH = APP_KT / "activities/SplashActivity.kt"
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
BASELINE_PROF = ROOT / "app/src/main/baseline-prof.txt"

violations: list[str] = []


def rel(path: Path) -> str:
    return str(path.relative_to(ROOT))


# --- Launch must not force a full reconcile ---------------------------------
main = MAIN.read_text()
if "scheduleLaunchReconcile" not in main:
    violations.append(f"{rel(MAIN)}: cold start must call scheduleLaunchReconcile (dirty-check path)")
if re.search(
    r"scheduleProviderReconcile\s*\(\s*this\s*,\s*immediate\s*=\s*true\s*\)",
    main,
):
    violations.append(
        f"{rel(MAIN)}: do not schedule an immediate full provider reconcile on every launch; "
        "use scheduleLaunchReconcile / force=false"
    )
if "roomSnapshotReceived" not in main or "config.messagesImported" not in main:
    violations.append(
        f"{rel(MAIN)}: Loading messages must wait only for a true first import "
        "(room snapshot + empty + !messagesImported), not providerReconcileActive"
    )
if "providerReconcileActive && inboxConversations.isEmpty()" in main:
    violations.append(
        f"{rel(MAIN)}: loading gate must not block on providerReconcileActive"
    )
# Before initMessenger, a resume follows a permission prompt: a reconcile then has no contacts.
if not re.search(r"if \(resumedBefore && messengerStarted\) \{[^}]*InboxRepository\.refreshInbox\(this\)", main) \
        or not re.search(r"fun initMessenger\(\) \{\s*messengerStarted = true", main):
    violations.append(f"{rel(MAIN)}: a resume must reconcile only after initMessenger set messengerStarted")
if "installSplashScreen" not in main or "setKeepOnScreenCondition" not in main:
    violations.append(
        f"{rel(MAIN)}: launcher must use Theme.SplashScreen keep-on-screen until the first Room snapshot"
    )

repo = REPO.read_text()
if "fun scheduleLaunchReconcile" not in repo:
    violations.append(f"{rel(REPO)}: missing scheduleLaunchReconcile")
conversation_repo = (REPO.parent / "ConversationRepository.kt").read_text()
if "needsFullReconcile" not in repo or "fun needsFullReconcile" not in conversation_repo \
        or "telephony.inboxThreadCount()" not in conversation_repo:
    violations.append(f"{rel(REPO)}: launch reconcile must dirty-check via ConversationRepository.needsFullReconcile")
if "InboxReconciler.syncRecentWindow" not in repo:
    violations.append(
        f"{rel(REPO)}: a clean dirty-check must still sync the recent Telephony window "
        "(InboxReconciler.syncRecentWindow), or threads changed elsewhere stay stale on resume"
    )
# DefaultSmsChangedReceiver only records forceReconcilePending; the reconcile reads it, runs the
# full pass (InboxRepositoryTest), and clears it only after that pass succeeded.
if not re.search(r"providerReconcilePass\(force, requested\)", repo) or not re.search(
    r"onFinished = \{\s*handler\.post \{\s*if \(requested(?:\s*&&\s*[^{\n]+)?\)\s*\{?\s*context\.config\.forceReconcilePending = false",
    repo,
):
    violations.append(
        f"{rel(REPO)}: a pending forceReconcilePending must pick the full pass and be cleared only after it finished"
    )
if "force: Boolean = true" not in repo and "force: Boolean =" not in repo:
    violations.append(f"{rel(REPO)}: scheduleProviderReconcile needs a force flag for dirty-check launches")

# --- Bounded background executor -------------------------------------------
constants = COMMONS_CONSTANTS.read_text()
if "ExecutorService" not in constants and "Executors.newFixedThreadPool" not in constants:
    violations.append(
        f"{rel(COMMONS_CONSTANTS)}: ensureBackgroundThread must use a bounded executor, not raw Thread"
    )
if re.search(r"Thread\s*\{[^}]*\}\s*\.start\s*\(\s*\)", constants):
    violations.append(
        f"{rel(COMMONS_CONSTANTS)}: unbounded Thread {{ }}.start() reintroduced in ensureBackgroundThread"
    )

# --- No SplashActivity launcher hop ----------------------------------------
if SPLASH.is_file():
    violations.append(f"{rel(SPLASH)}: remove SplashActivity; MainActivity is the launcher")
manifest = MANIFEST.read_text()
if "SplashActivity" in manifest:
    violations.append(f"{rel(MANIFEST)}: SplashActivity must not remain in the manifest")
if 'android:name=".activities.MainActivity"' not in manifest:
    violations.append(f"{rel(MANIFEST)}: MainActivity must be declared")
entries = re.findall(r"<(activity|activity-alias)\b([^>]*)>((?:(?!</?activity)[\s\S])*)</\1>", manifest)
launchers = [(kind, dict(re.findall(r'android:(\w+)="([^"]*)"', attrs))) for kind, attrs, body in entries
             if "android.intent.category.LAUNCHER" in body]
icons = re.findall(r'^    [A-Z]+\(AppPalette\.\w+, "(\w+)"', (APP_KT / "helpers/AppIcon.kt").read_text(), re.M)
if [(kind, attrs["name"]) for kind, attrs in launchers] != [("activity-alias", f".activities.{icon}") for icon in icons]:
    violations.append(f"{rel(MANIFEST)}: the launcher entries must be the aliases of AppIcon.kt, in its order: {icons}")
if any(attrs.get("targetActivity") != ".activities.MainActivity" for _, attrs in launchers):
    violations.append(f"{rel(MANIFEST)}: every launcher entry must open MainActivity")
if [attrs.get("enabled") for _, attrs in launchers] != ["true"] + ["false"] * (len(launchers) - 1):
    violations.append(f"{rel(MANIFEST)}: only the first launcher entry (AppIcon.DEFAULT) may be enabled")
if "Theme.Afsh.Splash" not in manifest:
    violations.append(f"{rel(MANIFEST)}: MainActivity must use Theme.Afsh.Splash")

# --- Backup cannot restore a stale cache or import flag ---------------------
if 'android:allowBackup="false"' not in manifest \
        or 'android:dataExtractionRules="@xml/data_extraction_rules"' not in manifest:
    violations.append(f"{rel(MANIFEST)}: allowBackup must be false with data_extraction_rules")
rules = (ROOT / "app/src/main/res/xml/data_extraction_rules.xml").read_text()
for section in ("cloud-backup", "device-transfer"):
    body = re.search(rf"<{section}>(.*?)</{section}>", rules, re.S)
    for domain in ("root", "file", "database", "sharedpref", "external"):
        if body is None or f'<exclude domain="{domain}" path="." />' not in body[1]:
            violations.append(f"data_extraction_rules.xml: {section} must exclude {domain}")

# --- Baseline profile: every method rule needs a (...) descriptor ----------
# profgen RuleFragmentParser.wildCard/parseMethodName throws
# StringIndexOutOfBoundsException on `->Name*` without `(...)`.
if not BASELINE_PROF.is_file():
    violations.append(f"{rel(BASELINE_PROF)}: missing baseline profile")
else:
    method_rule = re.compile(r"^[HSP]*L[^;]+;->(.+)$")
    for lineno, raw in enumerate(BASELINE_PROF.read_text().splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#") or ";->" not in line:
            continue
        match = method_rule.match(line)
        if match is None:
            violations.append(f"{rel(BASELINE_PROF)}:{lineno}: unparseable method rule: {line}")
            continue
        rest = match.group(1)
        if "(" not in rest:
            violations.append(
                f"{rel(BASELINE_PROF)}:{lineno}: method rule missing (...) descriptor "
                f"(use e.g. ->Name*(**)**): {line}"
            )

if violations:
    print("Cold-start check failed:")
    for item in violations:
        print(f"  {item}")
    sys.exit(1)

print("PASS: cold-start guards")
