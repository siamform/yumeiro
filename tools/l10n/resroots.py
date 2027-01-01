"""Restructure P2-11c-1: the resource folders whose strings ship in the app.

The app's own folder first, then each feature-* and core-android-* module's src/main/res (sorted), because the APK
merges them all: a string that moved into a module (the widget's, P2-11c) still counts for coverage and the checks.
Tools that write strings (add_strings, build_translations, ai_translate, extract_*, english_variants) still write only
the app's folder; a module's strings are edited in the module.
"""
from pathlib import Path


def res_roots(root: Path) -> list:
    mods = sorted(p for p in root.iterdir() if p.is_dir() and p.name.startswith(("feature-", "core-android-")))
    return [root / "app/src/main/res"] + [m / "src/main/res" for m in mods if (m / "src/main/res").is_dir()]
