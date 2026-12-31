#!/usr/bin/env bash
# Restructure P1-10 (rebuild D-017): report the app's string edges — app classes named in string literals
# ("dev.asfakul.yumeiro.x.Y", used by Class.forName / reflection) and META-INF/services entries. Gradle and the
# import-based rules can't see these, so a feature migration (Phase 2) must carry them. Report only, never fails:
# core modules are blocked from having any by scripts/ci/module_rules.sh.
set -euo pipefail
cd "$(dirname "$0")/../.."
src=app/src/main
pat='"dev\.asfakul\.yumeiro\.[A-Za-z0-9_.$]+'
# Intent action strings ("dev.asfakul.yumeiro.OPEN_TITLE", all capitals) are not class names and are left out.
# AndroidManifest.xml class names are covered by the level-1 maps (manifest section), not here.
hits=$(grep -rhoE --include='*.kt' --include='*.java' "$pat" "$src" | grep -vE '\.[A-Z0-9_]+$' || true)
total=$(printf '%s' "$hits" | grep -c . || true)
unique=$(printf '%s\n' "$hits" | grep . | sort -u | grep -c . || true)
files=$(grep -rnoE --include='*.kt' --include='*.java' "$pat" "$src" | grep -vE '\.[A-Z0-9_]+$' | cut -d: -f1 | sort -u | grep -c . || true)
services=$(find "$src/resources/META-INF/services" -type f 2>/dev/null | sort || true)
{
  echo "### App string edges (D-017, report only)"
  echo
  echo "$total string references to app classes or package prefixes ($unique unique) in $files files under \`$src\`."
  echo
  echo "| Target package | Unique names |"
  echo "|---|---|"
  printf '%s\n' "$hits" | grep . | sort -u \
    | sed -E -e 's/^"dev\.asfakul\.yumeiro\.([a-z0-9_]+)\..*/\1/' -e 's/^"dev\.asfakul\.yumeiro\.[A-Z].*/(root)/' | sort | uniq -c | sort -rn \
    | awk '{printf "| `%s` | %s |\n", $2, $1}'
  echo
  echo "| Source file | References |"
  echo "|---|---|"
  grep -rnoE --include='*.kt' --include='*.java' "$pat" "$src" | grep -vE '\.[A-Z0-9_]+$' | cut -d: -f1 | sort | uniq -c \
    | sort -k1,1rn -k2 | awk '{printf "| `%s` | %s |\n", $2, $1}'
  echo
  # FeatureContainment matches crash stack frames against relative package strings (".player.", ".online.download.").
  # Moving a package without updating these silently blames the wrong feature (or none) for a crash.
  fc=$src/java/dev/asfakul/yumeiro/diagnostics/FeatureContainment.kt
  if [ -f "$fc" ]; then
    rows=$(grep -oE '^ +[A-Z_]+\("[^"]*", listOf\([^)]*\)' "$fc" | sed -E 's/^ +([A-Z_]+)\("[^"]*", listOf\(([^)]*)\)/\1|\2/' || true)
    echo "FeatureContainment package prefixes ($(printf '%s\n' "$rows" | grep -c .) features, \`$fc\`):"
    echo
    echo "| Feature | Prefixes |"
    echo "|---|---|"
    printf '%s\n' "$rows" | grep . | awk -F'|' '{gsub(/"/, "`", $2); printf "| %s | %s |\n", $1, $2}'
    echo
  fi
  if [ -n "$services" ]; then
    echo "META-INF/services:"
    for f in $services; do echo "- \`$(basename "$f")\` → $(grep -v '^#' "$f" | tr '\n' ' ')"; done
  else
    echo "META-INF/services: none"
  fi
} | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
