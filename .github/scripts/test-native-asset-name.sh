#!/usr/bin/env bash
# Tests for native-asset-name.sh: the release asset name per version, runner.os and runner.arch, and its refusals.
# Run: .github/scripts/test-native-asset-name.sh
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/native-asset-name.sh"
failures=0

check() {  # check <name> <expected stdout> <arguments...>
  local name=$1 expected=$2 actual
  shift 2
  actual=$("$script" "$@" 2> /dev/null) || true
  if [ "$actual" = "$expected" ]; then echo "ok   $name"; else echo "FAIL $name: expected '$expected', got '$actual'"; failures=$((failures + 1)); fi
}
refuses() {  # refuses <name> <expected stderr> <arguments...>: exit 1, the message on stderr, nothing on stdout
  local name=$1 message=$2 out err code=0
  shift 2
  out=$("$script" "$@" 2> "$stubs/err") || code=$?
  err=$(cat "$stubs/err")
  if [ "$code" -eq 1 ] && [ -z "$out" ] && [ "$err" = "$message" ]; then echo "ok   $name"
  else echo "FAIL $name: exit $code, stdout '$out', stderr '$err'"; failures=$((failures + 1)); fi
}
stubs=$(mktemp -d)
trap 'rm -rf "${stubs:?}"' EXIT

check "Linux X64" "fast-crap-2.0.0-linux-x64" 2.0.0 Linux X64
check "macOS ARM64" "fast-crap-2.0.0-macos-arm64" 2.0.0 macOS ARM64
check "Windows X64 gets .exe" "fast-crap-2.0.0-windows-x64.exe" 2.0.0 Windows X64
check "another version" "fast-crap-10.21.3-linux-x64" 10.21.3 Linux X64

refuses "empty version" "native-asset-name: the version must be MAJOR.MINOR.PATCH, got ''" "" Linux X64
refuses "a v prefix" "native-asset-name: the version must be MAJOR.MINOR.PATCH, got 'v2.0.0'" v2.0.0 Linux X64
refuses "no arguments" "usage: native-asset-name.sh <version> <runner.os> <runner.arch>"
refuses "two arguments" "usage: native-asset-name.sh <version> <runner.os> <runner.arch>" 2.0.0 Linux
refuses "four arguments" "usage: native-asset-name.sh <version> <runner.os> <runner.arch>" 2.0.0 Linux X64 extra
refuses "macOS X64" "no native build for macOS X64" 2.0.0 macOS X64
refuses "Linux ARM64" "no native build for Linux ARM64" 2.0.0 Linux ARM64
refuses "lowercase linux" "no native build for linux X64" 2.0.0 linux X64

[ "$failures" -eq 0 ] && echo "all passed" || { echo "$failures failed"; exit 1; }
