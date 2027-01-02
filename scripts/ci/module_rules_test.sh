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
c_str_edge()      { mod core-a; src core-a 'val k = Class.forName("dev.asfakul.yumeiro.ui.Foo")'; }
c_droid_str_edge(){ mod core-android-b; src core-android-b 'val n = "dev.asfakul.yumeiro.online.Bar"'; }
c_other_string()  { mod core-android-b; src core-android-b 'val k = Class.forName("android.os.SystemProperties")'; }
c_services()      { mod core-a; mkdir -p core-a/src/main/resources/META-INF/services; echo 'dev.asfakul.yumeiro.X' > core-a/src/main/resources/META-INF/services/kotlinx.Y; }
toml()            { mkdir -p gradle; printf '%s\n' '[libraries]' 'ui = { group = "g", name = "ui" }' 'bom = { group = "g", name = "bom", version = "1" }' 'ok = { module = "g:ok", version = "2" }' > gradle/libs.versions.toml; }
c_bom_impl()      { toml; mod core-android-b 'implementation(platform(libs.bom))' 'api(libs.ui)'; }
c_bom_api()       { toml; mod core-android-b 'api(platform(libs.bom))' 'api(libs.ui)'; }
c_versioned_api() { toml; mod core-android-b 'api(libs.ok)'; }
c_versionless_impl() { toml; mod feature-w 'implementation(platform(libs.bom))' 'implementation(libs.ui)'; }
run_case "core-android depends on core"          0 c_ok
run_case "core depends on core-android"          1 c_pure_on_droid
run_case "core-android depends on :app"          1 c_droid_on_app
run_case "core-android imports android.*"        0 c_droid_android
run_case "core imports android.*"                1 c_pure_android
run_case "core-android imports app UI"           1 c_droid_ui
run_case "core-android depends on core-android"  0 c_droid_droid
run_case "core names an app class in a string"   1 c_str_edge
run_case "core-android names an app class"       1 c_droid_str_edge
run_case "core-android Class.forName non-app"    0 c_other_string
run_case "core has META-INF/services"            1 c_services
run_case "versionless api, BOM only implementation" 1 c_bom_impl
run_case "versionless api, BOM api"              0 c_bom_api
run_case "versioned api"                         0 c_versioned_api
run_case "versionless implementation"            0 c_versionless_impl
exit $pass
