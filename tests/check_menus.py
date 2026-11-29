#!/usr/bin/env python3
"""Every overflow menu goes through AfshMenu.kt, every menu/setting/sheet/destination row goes
through ListRow.kt (AfshListRow), and focused settings subpages / choice sheets stay icon-free.

Fails when:
- DropdownMenu or DropdownMenuItem is imported outside ui/components/AfshMenu.kt,
- AfshMenu.kt omits AfshDropdownMenu, AfshMenuItem, required icon, or ListRowTokens sizing,
- SettingRows.kt, Panels.kt or AfshSheet.kt bypasses AfshListRow,
- raw Material 3 ListItem is imported anywhere outside ConversationRow.kt,
- focused subpage/choice files pass `icon =` to SettingItem / NavigationSetting / SwitchSetting / RadioSetting.
"""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1] / 'app/src/main/kotlin'
components = root / 'com/afsh/messages/ui/components'
menu_owner = components / 'AfshMenu.kt'
row_owner = components / 'ListRow.kt'
violations = []

assert menu_owner.exists(), 'ui/components/AfshMenu.kt is missing'
assert row_owner.exists(), 'ui/components/ListRow.kt is missing'

menu_src = menu_owner.read_text()
for needed in ('fun AfshDropdownMenu(', 'fun AfshMenuItem(', 'icon: AfshIcon', 'ListRowTokens.IconSize', 'ListRowTokens.MinHeight'):
    if needed not in menu_src:
        violations.append(f'{menu_owner.relative_to(root)}: must define/use {needed}')

row_src = row_owner.read_text()
for needed in ('object ListRowTokens', 'fun ListLeadingTile(', 'fun AfshListRow('):
    if needed not in row_src:
        violations.append(f'{row_owner.relative_to(root)}: must define {needed}')

for consumer in (components / 'SettingRows.kt', components / 'Panels.kt', components / 'AfshSheet.kt'):
    if 'AfshListRow(' not in consumer.read_text():
        violations.append(f'{consumer.relative_to(root)}: must build rows on AfshListRow')

dropdown_import = re.compile(r'import androidx\.compose\.material3\.(?:DropdownMenu|DropdownMenuItem)\b')
listitem_import = re.compile(r'import androidx\.compose\.material3\.ListItem\b')
listitem_allowed = {components / 'ConversationRow.kt'}

for path in sorted(root.rglob('*.kt')):
    text = path.read_text()
    for number, line in enumerate(text.splitlines(), 1):
        if path != menu_owner and dropdown_import.search(line):
            violations.append(f'{path.relative_to(root)}:{number}: raw DropdownMenu; use AfshDropdownMenu / AfshMenuItem')
        if path not in listitem_allowed and listitem_import.search(line):
            violations.append(f'{path.relative_to(root)}:{number}: raw ListItem; use AfshListRow')

# Focused settings subpages and choice sheets stay icon-free so every row aligns on one vertical rail.
subpage_files = [
    root / 'com/afsh/messages/ui/settings/SettingsPages.kt',
    root / 'com/afsh/messages/ui/spam/BlockRulesScreen.kt',
    root / 'com/afsh/messages/ui/spam/SpamAndBlockingSheet.kt',
    root / 'com/afsh/messages/ui/details/ConversationDetailsScreen.kt',
]
setting_call = re.compile(r'\b(?:SettingItem|NavigationSetting|SwitchSetting|RadioSetting)\(')


def call_args(text, pattern):
    for match in pattern.finditer(text):
        depth, end = 1, match.end()
        while depth and end < len(text):
            depth += {'(': 1, ')': -1}.get(text[end], 0)
            end += 1
        yield text.count('\n', 0, match.start()) + 1, text[match.end():end - 1]


for path in subpage_files:
    for number, args in call_args(path.read_text(), setting_call):
        if re.search(r'\bicon\s*=', args):
            violations.append(
                f'{path.relative_to(root)}:{number}: decorative icon in subpage/choice setting row; keep icons for top-level hubs and action menus',
            )

assert not violations, '\n'.join(violations)
print('Menu and list-row checks passed')
