#!/usr/bin/env bash
# Tests for native-smoke.sh with stand-ins for the native binary: a stub that runs the jar must pass every
# row; a stub that prints one more line, one that exits 3 and a missing binary must fail.
# Run: .github/scripts/test-native-smoke.sh <fast-crap-cli-...-all.jar>
set -euo pipefail

[ $# -eq 1 ] || { echo "usage: test-native-smoke.sh <cli jar>" >&2; exit 2; }
here="$(cd "$(dirname "$0")" && pwd)"
smoke="$here/native-smoke.sh"
jar="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
target="$(dirname "$here")/../fast-crap-cli/target"
stubs="$(mktemp -d)"
trap 'rm -rf "${stubs:?}"' EXIT
failures=0

stub() {  # stub <name> <command after the jar run>: a script standing in for the native binary
  printf '#!/usr/bin/env bash\njava -jar "%s" "$@"\ncode=$?\n%s\n' "$jar" "$2" > "$stubs/$1"
  chmod +x "$stubs/$1"
}
stub runs-the-jar 'exit $code'
stub extra-line 'echo "one more line"; exit $code'
stub exits-three 'exit 3'

run() {  # run <binary> [extra arguments]: output and exit code of the smoke script, temporary files counted
  local tmp; tmp=$(mktemp -d)
  code=0
  output=$(TMPDIR="$tmp" "$smoke" "$1" "$jar" "${@:2}" 2>&1) || code=$?
  left=$(find "$tmp" -mindepth 1 | wc -l | tr -d ' ')
  rm -r "$tmp"
}
check() {  # check <name> <condition result>
  if [ "$2" = yes ]; then echo "ok   $1"; else echo "FAIL $1"; echo "$output" | head -30; failures=$((failures + 1)); fi
}
yes_if() { if "$@"; then echo yes; else echo no; fi; }
contains() { grep -q -- "$1" <<< "$output"; }

run "$stubs/runs-the-jar"
check "a binary that is the jar: every row ok, exit 0" "$(yes_if test "$code" -eq 0)"
check "a binary that is the jar: rows named" "$(yes_if contains '^ok   version$')"
check "a binary that is the jar: php-clover named" "$(yes_if contains '^ok   php-clover$')"
check "a binary that is the jar: no FAIL" "$(yes_if test -z "$(grep '^FAIL' <<< "$output" || true)")"
check "a binary that is the jar: nothing left behind" "$(yes_if test "$left" -eq 0)"

run "$stubs/extra-line"
check "one extra stdout line: exit 1" "$(yes_if test "$code" -eq 1)"
check "one extra stdout line: FAIL php-clover with the diff" "$(yes_if contains '^FAIL php-clover:')"
check "one extra stdout line: nothing left behind" "$(yes_if test "$left" -eq 0)"
check "one extra stdout line: the FAIL shows the binary's stdout" "$(yes_if contains '^  binary stdout:$')"
check "one extra stdout line: the FAIL shows the binary's stderr" "$(yes_if contains '^  binary stderr:$')"
check "one extra stdout line: the FAIL shows the merged output of a row that merges" "$(yes_if contains '^  binary stdout and stderr merged:$')"
check "one extra stdout line: the shown stdout holds the extra line" "$(yes_if contains '^    | one more line$')"

run "$stubs/exits-three"
check "exit code 3: exit 1" "$(yes_if test "$code" -eq 1)"
check "exit code 3: FAIL php-clover" "$(yes_if contains '^FAIL php-clover:')"

run "$stubs/does-not-exist"
check "a binary that does not exist: exit 1" "$(yes_if test "$code" -eq 1)"
check "a binary that does not exist: FAIL php-clover" "$(yes_if contains '^FAIL php-clover:')"
check "a binary that does not exist: nothing left behind" "$(yes_if test "$left" -eq 0)"

if [ -f "$target/jacoco.exec" ] && [ -d "$target/classes" ]; then
  run "$stubs/runs-the-jar" "$target/classes" "$target/jacoco.exec"
  check "with classes and exec: the java row is ok" "$(yes_if contains '^ok   java$')"
  check "with classes and exec: exit 0" "$(yes_if test "$code" -eq 0)"
fi

[ "$failures" -eq 0 ] && echo "all passed" || { echo "$failures failed"; exit 1; }
