#!/usr/bin/env bash
# Prints the release asset name of the native binary for a version and a GitHub runner's os and arch
# (runner.os, runner.arch): fast-crap-<version>-linux-x64, -macos-arm64 and -windows-x64.exe.
# Tests: .github/scripts/test-native-asset-name.sh
set -euo pipefail

[ $# -eq 3 ] || { echo "usage: native-asset-name.sh <version> <runner.os> <runner.arch>" >&2; exit 1; }
version=$1
os=$2
arch=$3

grep -qE '^[0-9]+\.[0-9]+\.[0-9]+$' <<< "$version" \
  || { echo "native-asset-name: the version must be MAJOR.MINOR.PATCH, got '$version'" >&2; exit 1; }

case "$os $arch" in
  "Linux X64") echo "fast-crap-$version-linux-x64" ;;
  "macOS ARM64") echo "fast-crap-$version-macos-arm64" ;;
  "Windows X64") echo "fast-crap-$version-windows-x64.exe" ;;
  *) echo "no native build for $os $arch" >&2; exit 1 ;;
esac
