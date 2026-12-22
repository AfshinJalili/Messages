#!/usr/bin/env python3
"""site/assets/rules.js must match the app's default spam patterns (tools/export_site_rules.py)."""
import pathlib
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
sys.exit(subprocess.run([sys.executable, str(ROOT / "tools/export_site_rules.py"), "--check"]).returncode)
