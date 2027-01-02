#!/usr/bin/env bash
# 22-Dec item 74 D: the module tree rules, checked in CI (Code style job).
#   - a core module (core-*) never depends on :app, a feature module (feature-*) or another module's internals;
#     core modules may depend on other core modules only;
#   - a feature module (feature-*) never depends on another feature module;
#   - no dependency cycles between core modules;
#   - core module sources never import Android or app UI (they stay pure).
# Restructure Phase 1 (rebuild ADR-0001, owner prompt 006): a second core namespace, core-android-*.
#   - core-* stays pure Kotlin (KMP-shareable) and must never depend on a core-android-* module;
#   - core-android-* may use Android APIs and may depend on core-* and other core-android-* modules only;
#   - core-android-* never imports app UI (dev.asfakul.yumeiro.ui.*).
# Restructure P1-10 (rebuild D-017): string edges. A class named in a string ("dev.asfakul.yumeiro.x.Y" for
# Class.forName / reflection) or listed in META-INF/services is a dependency Gradle and the import rules can't see.
#   - core-* and core-android-* main sources hold no "dev.asfakul.yumeiro.…" string and no META-INF/services file.
#     (The app's string edges are reported, not blocked: scripts/ci/string_edges_report.sh.)
set -euo pipefail
cd "$(dirname "$0")/../.."
fail=0
deps() { sed -n 's/.*project("\(:[a-z0-9-]*\)").*/\1/p' "$1/build.gradle.kts" 2>/dev/null | sort -u; }
for m in core-* feature-*; do
  [ -f "$m/build.gradle.kts" ] || continue
  for d in $(deps "$m"); do
    case "$m:$d" in
      core-android-*::core-*) ;;
      core-android-*:*) echo "::error file=$m/build.gradle.kts::android core module $m depends on $d (core-android modules depend on core modules only)"; fail=1 ;;
      core-*::core-android-*) echo "::error file=$m/build.gradle.kts::pure core module $m depends on Android module $d (core-* must stay pure)"; fail=1 ;;
      core-*::core-*) ;;
      core-*:*) echo "::error file=$m/build.gradle.kts::core module $m depends on $d (core modules depend on core modules only)"; fail=1 ;;
      feature-*::feature-*) echo "::error file=$m/build.gradle.kts::feature $m depends on feature $d"; fail=1 ;;
      feature-*::app) echo "::error file=$m/build.gradle.kts::feature $m depends on :app"; fail=1 ;;
    esac
  done
done
# Cycles among core modules (depth-first walk).
visit() { local m=$1 path=$2; for d in $(deps "$m"); do d=${d#:}; case " $path " in *" $d "*) echo "::error::module cycle: $path $d"; fail=1; continue;; esac; visit "$d" "$path $d"; done; }
for m in core-*; do [ -d "$m" ] && visit "$m" "$m"; done
for m in core-*; do
  [ -d "$m/src/main" ] || continue
  if hits=$(grep -rnE --include='*.kt' --include='*.java' '"dev\.asfakul\.yumeiro\.' "$m/src/main"); then
    echo "::error::$m names app classes in strings (hidden dependency, D-017):"; echo "$hits"; fail=1
  fi
  if [ -d "$m/src/main/resources/META-INF/services" ]; then
    echo "::error::$m has META-INF/services entries (hidden dependency, D-017):"; ls "$m/src/main/resources/META-INF/services"; fail=1
  fi
  case "$m" in
    core-android-*)
      # Restructure P2-23a (rebuild features/ui.md P2-23): the design system holds ui.theme / ui.motion /
      # ui.components itself, so an import of a ui.* package the module declares is its own code, not app UI.
      # Only those exact packages are allowed; every other ui.* import still fails (and Gradle would not resolve
      # an :app class of the same package anyway).
      own=$(grep -rhoE '^package dev\.asfakul\.yumeiro\.ui(\.[a-z0-9_]+)+' "$m/src/main" 2>/dev/null | sed 's/^package //' | sort -u || true)
      if hits=$(grep -rnE '^import dev\.asfakul\.yumeiro\.ui\.' "$m/src/main" | while IFS= read -r h; do
          imp=${h#*:import }; imp=${imp%% *}; pkg=${imp%.*}
          # A here-string, not a pipe: under pipefail, `grep -q` quitting early could fail printf (SIGPIPE).
          grep -qxF "$pkg" <<<"$own" || printf '%s\n' "$h"
        done | grep .); then
        echo "::error::$m must not import app UI:"; echo "$hits"; fail=1
      fi
      continue ;;
  esac
  if hits=$(grep -rnE '^import (android\.|androidx\.|dev\.asfakul\.yumeiro\.ui\.)' "$m/src/main"); then
    echo "::error::$m must stay pure (no Android or UI imports):"; echo "$hits"; fail=1
  fi
done
# ERR-003 (P2-11c-3): an `api(libs.x)` whose catalog entry has no version (a BOM gives it) needs the BOM as
# `api(platform(...))` too. Otherwise a module that uses this one without the BOM can't resolve it.
if [ -f gradle/libs.versions.toml ]; then
  if hits=$(python3 - <<'PY'
import glob, re, sys, tomllib
libs = tomllib.load(open("gradle/libs.versions.toml", "rb")).get("libraries", {})
def versionless(v):
    if isinstance(v, str): return v.count(":") < 2
    return "version" not in v and not (v.get("module", "").count(":") == 2)
bad = []
for f in sorted(glob.glob("core-*/build.gradle.kts") + glob.glob("feature-*/build.gradle.kts")):
    s = open(f).read()
    if re.search(r"\bapi\(platform\(", s): continue
    for m in re.finditer(r"\bapi\(libs\.([\w.]+)\)", s):
        key = m.group(1).replace(".", "-")
        if key in libs and versionless(libs[key]): bad.append(f"{f}: {m.group(0)} has no version and the BOM is not api")
print("\n".join(bad)); sys.exit(1 if bad else 0)
PY
); then :; else
    echo "::error::a versionless api library without an api BOM:"; echo "$hits"; fail=1
  fi
fi
[ "$fail" = 0 ] && echo "module rules: OK ($(ls -d core-* feature-* 2>/dev/null | tr '\n' ' '))"
exit $fail
