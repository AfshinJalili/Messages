#!/usr/bin/env python3
"""Writes site/assets/rules.js from the default patterns in SpamPatterns.kt.

The website lets a visitor try the app's own spam rules. The patterns have one owner, the app:
this copies them, and the scoring in the template below follows RuleBasedFilter.kt.
Usage: tools/export_site_rules.py [--check]
"""
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCE = ROOT / "app/src/main/kotlin/com/afsh/messages/helpers/SpamPatterns.kt"
TEMPLATE = ROOT / "tools/site_rules_template.js"
OUTPUT = ROOT / "site/assets/rules.js"
GROUPS = ["CODE_WORDS", "CODE", "TRANSACTIONAL", "PROMO_STRONG", "MARKETING", "PROMO_EMOJI"]
LITERAL = r'"((?:[^"\\]|\\.)*)"'


def unescape(literal: str) -> str:
    """A Kotlin string literal's body as the text it stands for (\\uXXXX stays for the regex engine)."""
    return re.sub(r'\\([\\"$])', r"\1", literal)


def patterns(source: str) -> dict[str, list[str]]:
    constants = dict(re.findall(r"const val (\w+)\s*=\s*" + LITERAL, source))

    def expand(text: str) -> str:
        for _ in range(3):
            text = re.sub(r"\$\{(\w+)\}|\$([A-Z]\w*)", lambda m: constants.get(m[1] or m[2], m[0]), text)
        return text

    result = {}
    for group in GROUPS:
        body = source.split(f"SpamPatternGroup.{group} to listOf(", 1)[1].split("\n                ),", 1)[0]
        lines = [line for line in body.splitlines() if not line.strip().startswith("//")]
        result[group] = [unescape(expand(m)) for m in re.findall(LITERAL, "\n".join(lines))]
        if not result[group]:
            sys.exit(f"No patterns found for {group}: has SpamPatterns.kt changed shape?")
    return result


def render() -> str:
    rules = json.dumps(patterns(SOURCE.read_text("utf-8")), ensure_ascii=False).replace("], ", "],\n    ")
    return TEMPLATE.read_text("utf-8").replace("/*RULES*/{}", rules)


if __name__ == "__main__":
    expected = render()
    if "--check" in sys.argv:
        if not OUTPUT.exists() or OUTPUT.read_text("utf-8") != expected:
            sys.exit("site/assets/rules.js is stale. Run: python3 tools/export_site_rules.py")
        print("Site rules OK")
    else:
        OUTPUT.write_text(expected, "utf-8")
