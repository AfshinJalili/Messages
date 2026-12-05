"""Finds uses of a Kotlin symbol however the file reaches it, for the ownership checks
(tests/check_dialogs.py, check_sheets.py, check_menus.py). Not a check itself."""
import re


def _code_lines(text):
    """(line number, line) pairs with comment lines dropped and trailing // comments cut."""
    for number, line in enumerate(text.splitlines(), 1):
        if line.strip().startswith(('//', '*', '/*')):
            continue
        yield number, re.sub(r'\s//.*$', '', line)


def references(text, package, names=None):
    """(line number, name) for each use of `package.Name` in [text], for Name in [names], or any
    name when [names] is None: an explicit or aliased import, a fully qualified reference, or a
    wildcard import of [package] followed by a bare use of the name."""
    pkg = re.escape(package)
    name = r'\w+' if names is None else '|'.join(sorted(map(re.escape, names), key=len, reverse=True))
    qualified = re.compile(rf'(?<![\w.]){pkg}\.({name})\b')
    wildcard = re.compile(rf'^\s*import\s+{pkg}\.\*')
    lines = list(_code_lines(text))
    found = []
    wildcard_imported = False
    for number, line in lines:
        if wildcard.search(line):
            wildcard_imported = True
            if names is None:
                found.append((number, '*'))
            continue
        found.extend((number, match[1]) for match in qualified.finditer(line))
    if wildcard_imported and names is not None:
        bare = re.compile(rf'(?<![\w.])({name})\b')
        for number, line in lines:
            if not line.lstrip().startswith(('import ', 'package ')):
                found.extend((number, match[1]) for match in bare.finditer(line))
    return found
