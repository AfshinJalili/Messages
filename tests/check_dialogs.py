#!/usr/bin/env python3
"""Every dialog is drawn by ui/components/AfshDialog.kt on the stock Material 3 dialogs: reject raw
dialogs anywhere else in the app (imported, wildcard-imported or fully qualified), and a hand-built
frame inside it."""
from pathlib import Path
import re

from kotlin_refs import references

root = Path(__file__).resolve().parents[1] / 'app/src/main/kotlin'
frame = root / 'com/afsh/messages/ui/components/AfshDialog.kt'
# Package -> banned names (None: every name in the package).
banned = {
    'androidx.compose.ui.window': {'Dialog'},
    'androidx.compose.material3': {'AlertDialog', 'BasicAlertDialog', 'DatePickerDialog', 'TimePickerDialog'},
    'androidx.appcompat.app': {'AlertDialog', 'DatePickerDialog', 'TimePickerDialog'},
    'android.app': {'AlertDialog', 'DatePickerDialog', 'TimePickerDialog'},
    'com.google.android.material.dialog': None,
    'com.afsh.commons.dialogs': None,
}
# Commons' SecurityDialog (app lock PIN, pattern and fingerprint) has no AFSH replacement yet.
allowed = {('com.afsh.commons.dialogs', 'SecurityDialog')}
commons_builders = re.compile(r'\bgetAlertDialogBuilder\(|\bmaybeShowNumberPickerDialog\(')
violations = []
for path in root.rglob('*.kt'):
    if path == frame:
        continue
    text = path.read_text()
    hits = {number for package, names in banned.items()
            for number, name in references(text, package, names) if (package, name) not in allowed}
    hits |= {number for number, line in enumerate(text.splitlines(), 1) if commons_builders.search(line)}
    for number in sorted(hits):
        violations.append(f'{path.relative_to(root)}:{number}: raw dialog; use AfshDialog or a dialog built on it')

# The frame itself is the stock Material 3 alert dialog (and date picker dialog), styled by theme
# roles: no window-level Dialog, no hand-drawn Surface card, no fixed corner shape.
source = frame.read_text()
for needed in ('import androidx.compose.material3.AlertDialog', 'import androidx.compose.material3.DatePickerDialog'):
    if needed not in source:
        violations.append(f'{frame.relative_to(root)}: must build on {needed.removeprefix("import ")}')
for banned in ('import androidx.compose.ui.window.Dialog', 'import androidx.compose.material3.Surface', 'AfshCorners'):
    if banned in source:
        violations.append(f'{frame.relative_to(root)}: hand-built frame ({banned}); use the Material 3 dialog')
assert not violations, '\n'.join(violations)
print('Dialog checks passed')
