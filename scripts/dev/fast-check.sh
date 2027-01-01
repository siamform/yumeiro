#!/usr/bin/env bash
# FAST-1 (prompt 016): the same no-Gradle checks as the CI "Code style" job, in one local command, so a mistake is
# found in about a minute instead of after a CI run. It does not replace CI; it runs before each push.
#   scripts/dev/fast-check.sh [BASE]   (BASE for ktlint changed lines; default: merge-base with origin/restructure)
# Optional: set GITLEAKS and ACTIONLINT to binary paths to add the secret scan and the workflow lint.
set -uo pipefail
cd "$(git rev-parse --show-toplevel)"
BASE="${1:-$(git merge-base HEAD origin/restructure 2>/dev/null || git merge-base HEAD origin/main)}"
fail=0
run() { local name=$1; shift; echo "== $name"; if "$@"; then echo "   ok"; else echo "   FAILED: $name"; fail=1; fi; }
run "actions pinned"      scripts/ci/check_pinned_actions.sh
run "module rules"        scripts/ci/module_rules.sh
run "module rules self-test" scripts/ci/module_rules_test.sh
run "layer rules"         scripts/ci/layer_rules.sh
run "detekt (baseline)"   scripts/lint/detekt.sh
run "ktlint (changed lines vs ${BASE:0:8})" scripts/lint/ktlint.sh "$BASE"
run "data script tests"   python3 -m unittest discover -s .github/scripts -p 'test_*.py' -q
if [ -n "${GITLEAKS:-}" ]; then run "gitleaks (tree)" "$GITLEAKS" dir --redact --no-banner -c .gitleaks.toml .; fi
if [ -n "${ACTIONLINT:-}" ]; then
  changed=$(git diff --name-only "$BASE" -- .github/workflows | grep -E '\.ya?ml$' || true)
  if [ -n "$changed" ]; then run "actionlint (changed workflows)" "$ACTIONLINT" -shellcheck= $changed; fi
fi
[ "$fail" = 0 ] && echo "fast-check: all passed" || echo "fast-check: FAILED (see above)"
exit "$fail"
