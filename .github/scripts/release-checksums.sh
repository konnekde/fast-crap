#!/usr/bin/env bash
# Writes <dir>/SHA256SUMS for the files of a GitHub release: the three native binaries (names from
# native-asset-name.sh) and fast-crap-cli-<version>-all.jar, one "<sha256>  <name>" line each. Refuses a directory
# that holds anything else, so a missing binary or jar fails the release.
# With --binaries-only it checks that the directory holds exactly the three binaries and writes nothing.
# Tests: .github/scripts/test-release-checksums.sh
set -euo pipefail

binaries_only=false
if [ "${1:-}" = "--binaries-only" ]; then binaries_only=true; shift; fi
[ $# -eq 2 ] || { echo "usage: release-checksums.sh [--binaries-only] <dir> <version>" >&2; exit 1; }
dir=$1
version=$2
here="$(cd "$(dirname "$0")" && pwd)"

expected=$({
  "$here/native-asset-name.sh" "$version" Linux X64
  "$here/native-asset-name.sh" "$version" macOS ARM64
  "$here/native-asset-name.sh" "$version" Windows X64
  if [ "$binaries_only" = false ]; then echo "fast-crap-cli-$version-all.jar"; fi
} | sort)
found=$(ls "$dir" | sort)
[ "$found" = "$expected" ] || { printf 'release-checksums: %s must hold exactly:\n%s\nfound:\n%s\n' "$dir" "$expected" "$found" >&2; exit 1; }

if [ "$binaries_only" = false ]; then (cd "$dir" && sha256sum $expected > SHA256SUMS); fi
