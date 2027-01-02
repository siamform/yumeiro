"""BUG-011 (prompt 031): the strings.xml files are the only source of the translations.

tools/l10n/build_translations.py rebuilt values-ar / values-bn from tools/l10n/translations/{ar,bn}.tsv. Since r37 every
tool writes the XML (add_strings, ai_translate, extract_*, english_variants), so the tables fell 2863 rows behind and the
tool wrote only :app's folder, not the module that owns a key. Both were retired; this keeps a second source from
coming back. Run: python3 -m unittest discover -s .github/scripts -p 'test_*.py'
"""
import os
import unittest

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
L10N = os.path.join(ROOT, "tools", "l10n")


class L10nSourcesTest(unittest.TestCase):
    def test_no_translation_tables_next_to_the_xml(self):
        tables = os.path.join(L10N, "translations")
        left = sorted(f for f in os.listdir(tables) if f.endswith(".tsv")) if os.path.isdir(tables) else []
        self.assertEqual([], left, "translations live in each root's values-<lang>/strings.xml (BUG-011)")
        self.assertFalse(os.path.exists(os.path.join(L10N, "build_translations.py")), "retired with the tables (BUG-011)")

    def test_no_tool_reads_a_translation_table(self):
        users = []
        for name in sorted(os.listdir(L10N)):
            if name.endswith(".py"):
                with open(os.path.join(L10N, name), encoding="utf-8") as f:
                    text = f.read()
                if "translations/" in text or "build_translations" in text:
                    users.append(name)
        self.assertEqual([], users)


if __name__ == "__main__":
    unittest.main()
