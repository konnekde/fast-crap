#!/usr/bin/env bash
# Tests for native-checksums.sh on directories of dummy binaries.
# Run: .github/scripts/test-native-checksums.sh
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
script="$here/native-checksums.sh"
names="$here/native-asset-name.sh"
failures=0
stubs=$(mktemp -d)
trap 'rm -rf "${stubs:?}"' EXIT

binaries() {  # binaries <dir> <version>: the three dummy binaries of a release, each with its own content
  mkdir -p "$1"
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
  "$(printf windows | sha256sum | cut -d' ' -f1)" fast-crap-2.0.0-windows-x64.exe))
verdict "three binaries: SHA256SUMS holds exactly their three lines" "$(yes_if test "$(cat "$stubs/three/SHA256SUMS")" = "$expected")"
verdict "three binaries: sha256sum --check accepts it" "$(yes_if sh -c "cd '$stubs/three' && sha256sum --check --quiet SHA256SUMS")"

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

verdict "no arguments: exit 1" "$(yes_if test "$("$script" > /dev/null 2>&1; echo $?)" -eq 1)"

[ "$failures" -eq 0 ] && echo "all passed" || { echo "$failures failed"; exit 1; }
