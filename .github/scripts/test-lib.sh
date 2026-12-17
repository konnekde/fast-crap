# Shared by the test-*.sh scripts: source it with `. "$(dirname "$0")/test-lib.sh"`.
# A test counts its failures in $failures, reports a case with verdict and ends with finish.
failures=0

verdict() {  # verdict <name> <condition result>
  if [ "$2" = yes ]; then echo "ok   $1"; else echo "FAIL $1"; failures=$((failures + 1)); fi
}
yes_if() { if "$@"; then echo yes; else echo no; fi; }
finish() { [ "$failures" -eq 0 ] && echo "all passed" || { echo "$failures failed"; exit 1; }; }
