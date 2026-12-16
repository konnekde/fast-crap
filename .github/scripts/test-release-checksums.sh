#!/usr/bin/env bash
# Tests for release-checksums.sh on directories of dummy binaries and a dummy jar.
# Run: .github/scripts/test-release-checksums.sh
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
script="$here/release-checksums.sh"
names="$here/native-asset-name.sh"
failures=0
stubs=$(mktemp -d)
trap 'rm -rf "${stubs:?}"' EXIT

binaries() {  # binaries <dir> <version>: the release files, the three dummy binaries and the jar, each with its own content
  mkdir -p "$1"
  printf jar > "$1/fast-crap-cli-$2-all.jar"
  printf linux > "$1/$("$names" "$2" Linux X64)"
  printf macos > "$1/$("$names" "$2" macOS ARM64)"
  printf windows > "$1/$("$names" "$2" Windows X64)"
}
verdict() {  # verdict <name> <condition result>
  if [ "$2" = yes ]; then echo "ok   $1"; else echo "FAIL $1"; failures=$((failures + 1)); fi
}
yes_if() { if "$@"; then echo yes; else echo no; fi; }

binaries "$stubs/three" 2.0.0
"$script" "$stubs/three" 2.0.0 > /dev/null
expected=$( (cd "$stubs/three" && printf '%s  %s\n' \
  "$(printf linux | sha256sum | cut -d' ' -f1)" fast-crap-2.0.0-linux-x64 \
  "$(printf macos | sha256sum | cut -d' ' -f1)" fast-crap-2.0.0-macos-arm64 \
  "$(printf windows | sha256sum | cut -d' ' -f1)" fast-crap-2.0.0-windows-x64.exe \
  "$(printf jar | sha256sum | cut -d' ' -f1)" fast-crap-cli-2.0.0-all.jar))
verdict "three binaries and the jar: SHA256SUMS holds exactly their four lines" "$(yes_if test "$(cat "$stubs/three/SHA256SUMS")" = "$expected")"
verdict "three binaries and the jar: sha256sum --check accepts it" "$(yes_if sh -c "cd '$stubs/three' && sha256sum --check --quiet SHA256SUMS")"

verdict "three binaries and the jar: the jar alone is checkable with --ignore-missing" "$(yes_if sh -c "cd '$stubs/three' && mv fast-crap-2.0.0-linux-x64 gone && sha256sum --check --quiet --ignore-missing SHA256SUMS; code=\$?; mv gone fast-crap-2.0.0-linux-x64; exit \$code")"

binaries "$stubs/nojar" 2.0.0
rm "$stubs/nojar/fast-crap-cli-2.0.0-all.jar"
verdict "no jar: exit 1" "$(yes_if test "$("$script" "$stubs/nojar" 2.0.0 > /dev/null 2>&1; echo $?)" -eq 1)"
verdict "no jar: the message names the jar" "$(yes_if grep -q 'fast-crap-cli-2.0.0-all.jar' <<< "$("$script" "$stubs/nojar" 2.0.0 2>&1 || true)")"
verdict "no jar: no SHA256SUMS" "$(yes_if test ! -e "$stubs/nojar/SHA256SUMS")"

binaries "$stubs/two" 2.0.0
rm "$stubs/two/fast-crap-2.0.0-macos-arm64"
verdict "two binaries: exit 1" "$(yes_if test "$("$script" "$stubs/two" 2.0.0 > /dev/null 2>&1; echo $?)" -eq 1)"
verdict "two binaries: no SHA256SUMS" "$(yes_if test ! -e "$stubs/two/SHA256SUMS")"

binaries "$stubs/four" 2.0.0
printf 'x' > "$stubs/four/fast-crap-2.0.0-linux-arm64"
verdict "four binaries: exit 1" "$(yes_if test "$("$script" "$stubs/four" 2.0.0 > /dev/null 2>&1; echo $?)" -eq 1)"
verdict "four binaries: no SHA256SUMS" "$(yes_if test ! -e "$stubs/four/SHA256SUMS")"

binaries "$stubs/other" 1.9.0
verdict "binaries of another version: exit 1" "$(yes_if test "$("$script" "$stubs/other" 2.0.0 > /dev/null 2>&1; echo $?)" -eq 1)"

binaries "$stubs/before" 2.0.0
rm "$stubs/before/fast-crap-cli-2.0.0-all.jar"
verdict "--binaries-only, the three binaries: exit 0" "$(yes_if test "$("$script" --binaries-only "$stubs/before" 2.0.0 > /dev/null 2>&1; echo $?)" -eq 0)"
verdict "--binaries-only, the three binaries: no SHA256SUMS" "$(yes_if test ! -e "$stubs/before/SHA256SUMS")"
verdict "--binaries-only, a binary missing: exit 1" "$(yes_if test "$("$script" --binaries-only "$stubs/two" 2.0.0 > /dev/null 2>&1; echo $?)" -eq 1)"
verdict "--binaries-only, the jar beside them: exit 1" "$(yes_if test "$("$script" --binaries-only "$stubs/three" 2.0.0 > /dev/null 2>&1; echo $?)" -eq 1)"
verdict "--binaries-only, binaries of another version: exit 1" "$(yes_if test "$("$script" --binaries-only "$stubs/before" 1.9.0 > /dev/null 2>&1; echo $?)" -eq 1)"

verdict "no arguments: exit 1" "$(yes_if test "$("$script" > /dev/null 2>&1; echo $?)" -eq 1)"

[ "$failures" -eq 0 ] && echo "all passed" || { echo "$failures failed"; exit 1; }
