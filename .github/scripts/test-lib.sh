# Shared by the test-*.sh scripts: source it with `. "$(dirname "$0")/test-lib.sh"`.
# A test counts its failures in $failures, reports a case with verdict and ends with finish.
# The git it runs reads no user or system configuration and never prompts for credentials.
# $stubs is a scratch directory for stand-in commands and files, removed when the test exits.
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1 GIT_TERMINAL_PROMPT=0
failures=0
stubs=$(mktemp -d)
trap 'rm -rf "${stubs:?}"' EXIT

verdict() {  # verdict <name> <yes|no> [detail]: the detail follows the name on a failure
  if [ "$2" = yes ]; then echo "ok   $1"; else echo "FAIL $1${3:+: $3}"; failures=$((failures + 1)); fi
}
yes_if() { if "$@"; then echo yes; else echo no; fi; }
finish() { [ "$failures" -eq 0 ] && echo "all passed" || { echo "$failures failed"; exit 1; }; }
