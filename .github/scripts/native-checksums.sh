#!/usr/bin/env bash
# Writes <dir>/SHA256SUMS for the three native binaries of a release: one "<sha256>  <asset name>" line each, the
# names from native-asset-name.sh. Refuses a directory that holds anything else, so a missing leg fails the release.
# Tests: .github/scripts/test-native-checksums.sh
set -euo pipefail

[ $# -eq 2 ] || { echo "usage: native-checksums.sh <dir> <version>" >&2; exit 1; }
dir=$1
version=$2
here="$(cd "$(dirname "$0")" && pwd)"

expected=$({
  "$here/native-asset-name.sh" "$version" Linux X64
  "$here/native-asset-name.sh" "$version" macOS ARM64
  "$here/native-asset-name.sh" "$version" Windows X64
} | sort)
found=$(ls "$dir" | sort)
[ "$found" = "$expected" ] || { printf 'native-checksums: %s must hold exactly:\n%s\nfound:\n%s\n' "$dir" "$expected" "$found" >&2; exit 1; }

(cd "$dir" && sha256sum $expected > SHA256SUMS)
