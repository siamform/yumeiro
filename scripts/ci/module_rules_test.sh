#!/usr/bin/env bash
# Restructure Phase 1: self-test for module_rules.sh (core-* vs core-android-* namespaces). Builds throw-away module
# trees in a temp folder and checks that the rules pass or fail as expected.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
pass=0
run_case() { # name expect(0|1) setup-fn
  local name=$1 want=$2 fn=$3 t; t=$(mktemp -d)
  mkdir -p "$t/scripts/ci"; cp "$here/module_rules.sh" "$t/scripts/ci/"
  (cd "$t" && $fn)
  if (cd "$t" && bash scripts/ci/module_rules.sh >/dev/null 2>&1); then got=0; else got=1; fi
  rm -rf "$t"
  if [ "$got" = "$want" ]; then echo "ok   $name"; else echo "FAIL $name (want $want, got $got)"; pass=1; fi
}
mod() { mkdir -p "$1/src/main/kotlin"; printf '%s\n' "${@:2}" > "$1/build.gradle.kts"; }
src() { mkdir -p "$1/src/main/kotlin"; printf '%s\n' "$2" > "$1/src/main/kotlin/X.kt"; }
c_ok()            { mod core-a; mod core-android-b 'implementation(project(":core-a"))'; }
c_pure_on_droid() { mod core-a 'implementation(project(":core-android-b"))'; mod core-android-b; }
c_droid_on_app()  { mod core-android-b 'implementation(project(":app"))'; }
c_droid_android() { mod core-android-b; src core-android-b 'import android.content.Context'; }
c_pure_android()  { mod core-a; src core-a 'import android.content.Context'; }
c_droid_ui()      { mod core-android-b; src core-android-b 'import dev.asfakul.yumeiro.ui.Foo'; }
c_droid_droid()   { mod core-android-b 'implementation(project(":core-android-c"))'; mod core-android-c; }
run_case "core-android depends on core"          0 c_ok
run_case "core depends on core-android"          1 c_pure_on_droid
run_case "core-android depends on :app"          1 c_droid_on_app
run_case "core-android imports android.*"        0 c_droid_android
run_case "core imports android.*"                1 c_pure_android
run_case "core-android imports app UI"           1 c_droid_ui
run_case "core-android depends on core-android"  0 c_droid_droid
exit $pass
