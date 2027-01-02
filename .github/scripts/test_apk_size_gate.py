"""P1-10 unit tests for apk_size_gate.py: python3 -m unittest discover -s .github/scripts -p 'test_*.py'"""
import contextlib
import io
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import apk_size_gate as g  # noqa: E402

BASE = {"mobile": 1_000_000, "tv": 2_000_000}


class ApkSizeGateTest(unittest.TestCase):
    def test_exactly_one_percent_passes(self):
        _, over, _ = g.compare(BASE, {"mobile": 1_010_000, "tv": 2_020_000})
        self.assertEqual(over, [])

    def test_one_byte_over_one_percent_fails(self):
        _, over, _ = g.compare(BASE, {"mobile": 1_010_001, "tv": 2_000_000})
        self.assertEqual(over, ["mobile"])

    def test_shrinking_passes(self):
        _, over, _ = g.compare(BASE, {"mobile": 900_000, "tv": 1_000_000})
        self.assertEqual(over, [])

    def test_each_flavor_is_checked(self):
        _, over, _ = g.compare(BASE, {"mobile": 1_000_000, "tv": 2_100_000})
        self.assertEqual(over, ["tv"])

    def test_justification_line_is_read(self):
        body = "Summary\n\nAPK size justification: adds the new player codec (owner approved)\n"
        self.assertEqual(g.justification(body), "adds the new player codec (owner approved)")

    def test_empty_or_missing_justification_is_none(self):
        self.assertIsNone(g.justification("APK size justification:   \n"))
        self.assertIsNone(g.justification(""))
        self.assertIsNone(g.justification(None))

    def test_report_has_both_flavors_and_cumulative_columns(self):
        lines, _, _ = g.compare(BASE, BASE)
        text = "\n".join(lines)
        self.assertIn("| mobile | 1,000,000 | 1,000,000 | +0 B (+0.0000 %)", text)
        self.assertIn("| tv |", text)
        self.assertIn("vs v2.6.4", text)

    def test_koin_case_from_evidence_passes(self):
        # evidence/apk-size-koin.md (rebuild repo): phone +13,128 B on the review APK = +0.0050 %.
        base = {"mobile": 264_119_919, "tv": 223_560_700}
        _, over, _ = g.compare(base, {"mobile": 264_119_919 + 13_128, "tv": 223_560_700 - 1_692})
        self.assertEqual(over, [])

    def test_sizes_reads_one_apk_per_flavor(self):
        with tempfile.TemporaryDirectory() as root:
            for flavor, n in (("mobile", 3), ("tv", 5)):
                d = os.path.join(root, flavor, "release")
                os.makedirs(d)
                with open(os.path.join(d, f"app-{flavor}-release-unsigned.apk"), "wb") as f:
                    f.write(b"x" * n)
                with open(os.path.join(d, "output-metadata.json"), "w") as f:
                    f.write("{}")
            self.assertEqual(g.sizes(root), {"mobile": 3, "tv": 5})

    def test_sizes_fails_without_an_apk(self):
        with tempfile.TemporaryDirectory() as root:
            os.makedirs(os.path.join(root, "mobile", "release"))
            with self.assertRaises(SystemExit):
                g.sizes(root)

    def test_compare_cli_exit_codes(self):
        with tempfile.TemporaryDirectory() as t:
            b, h = os.path.join(t, "b.json"), os.path.join(t, "h.json")
            with open(b, "w") as f:
                json.dump(BASE, f)
            with open(h, "w") as f:
                json.dump({"mobile": 1_020_000, "tv": 2_000_000}, f)
            env = dict(os.environ)
            try:
                os.environ.pop("GITHUB_STEP_SUMMARY", None)
                # Output is captured: printed in CI, the gate's "::error::" line became a real job annotation.
                out = io.StringIO()
                with contextlib.redirect_stdout(out):
                    os.environ["PR_BODY"] = ""
                    self.assertEqual(g.main(["x", "compare", b, h]), 1)
                    os.environ["PR_BODY"] = "APK size justification: measured, owner OK"
                    self.assertEqual(g.main(["x", "compare", b, h]), 0)
                self.assertIn("::error::APK grows more than 1 %", out.getvalue())
            finally:
                os.environ.clear()
                os.environ.update(env)


if __name__ == "__main__":
    unittest.main()
