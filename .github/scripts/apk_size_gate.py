#!/usr/bin/env python3
"""Restructure P1-10 / rebuild ADR-0011: APK size gate, per pull request against its base.

Usage:
  apk_size_gate.py sizes <apk root> <out.json>
      Write {"mobile": bytes, "tv": bytes} for the release APKs under <apk root>/<flavor>/release/.
  apk_size_gate.py compare <base.json> <head.json>
      Print a Markdown report and fail (exit 1) if an APK grows by more than 1 % against the base,
      unless the pull request description has a justification line (ADR-0011, owner decision prompt 005:
      "A PR that grows the APK by more than 1 % needs an explicit justification in its description").
      The description is read from the PR_BODY environment variable.

Both sides are built the same way in CI (unsigned release, R8 on, no build secrets), so the difference is the
change made by the pull request. The cumulative lines compare against the published release assets, which are
signed and built with secrets, so they are approximate (a few KB).
"""
import json
import os
import re
import sys

LIMIT_PCT = 1.0
FLAVORS = ("mobile", "tv")
# Universal APK bytes from the GitHub releases (ADR-0011 tables).
RELEASES = {
    "v2.6.4": {"mobile": 149_848_078, "tv": 111_261_076},
    "v2.7.3": {"mobile": 264_119_919, "tv": 223_560_700},
}
JUSTIFICATION = re.compile(r"^\s*APK size justification:\s*(\S.*)$", re.IGNORECASE | re.MULTILINE)


def sizes(root):
    """Bytes of the one release APK per flavor. Fails if a flavor has none or more than one."""
    out = {}
    for flavor in FLAVORS:
        d = os.path.join(root, flavor, "release")
        apks = sorted(f for f in os.listdir(d) if f.endswith(".apk")) if os.path.isdir(d) else []
        if len(apks) != 1:
            raise SystemExit(f"{d}: expected one release APK, found {apks}")
        out[flavor] = os.path.getsize(os.path.join(d, apks[0]))
    return out


def pct(new, old):
    return (new - old) * 100.0 / old


def justification(body):
    m = JUSTIFICATION.search(body or "")
    return m.group(1).strip() if m else None


def compare(base, head, body=""):
    """Returns (report lines, failed flavors, justification text or None)."""
    lines = [
        "### APK size (release, unsigned, R8) vs the PR base",
        "",
        "| APK | Base bytes | PR bytes | Change | vs v2.6.4 | vs v2.7.3 |",
        "|---|---|---|---|---|---|",
    ]
    over = []
    for flavor in FLAVORS:
        b, h = base[flavor], head[flavor]
        p = pct(h, b)
        if p > LIMIT_PCT:
            over.append(flavor)
        cum = " | ".join(f"{pct(h, RELEASES[r][flavor]):+.2f} %" for r in ("v2.6.4", "v2.7.3"))
        lines.append(f"| {flavor} | {b:,} | {h:,} | {h - b:+,} B ({p:+.4f} %) | {cum} |")
    why = justification(body)
    lines.append("")
    lines.append(f"Limit: +{LIMIT_PCT:g} % per PR (ADR-0011). The v2.6.4 / v2.7.3 columns are approximate (signed release assets).")
    if over:
        if why:
            lines.append(f"Over the limit ({', '.join(over)}), justified in the PR description: {why}")
        else:
            lines.append(f"Over the limit ({', '.join(over)}). Add a line `APK size justification: <why>` to the PR description.")
    return lines, over, why


def main(argv):
    if len(argv) == 4 and argv[1] == "sizes":
        with open(argv[3], "w") as f:
            json.dump(sizes(argv[2]), f)
        return 0
    if len(argv) == 4 and argv[1] == "compare":
        with open(argv[2]) as f:
            base = json.load(f)
        with open(argv[3]) as f:
            head = json.load(f)
        lines, over, why = compare(base, head, os.environ.get("PR_BODY", ""))
        report = "\n".join(lines)
        print(report)
        summary = os.environ.get("GITHUB_STEP_SUMMARY")
        if summary:
            with open(summary, "a") as f:
                f.write(report + "\n")
        if over and not why:
            print(f"::error::APK grows more than {LIMIT_PCT:g} % vs the PR base ({', '.join(over)}) without a justification")
            return 1
        return 0
    print(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
