#!/usr/bin/env bash
# Runs the linux-x64 native binary inside a container image that has no Java and checks the PHP Clover fixture run:
# exit 1 and the Scored line. Exits 1 when the image has a java, or the run differs.
# Usage: native-no-java.sh <image> <binary>, e.g. native-no-java.sh php:8.4.28-cli fast-crap-cli/target/fast-crap
set -euo pipefail

[ $# -eq 2 ] || { echo "usage: native-no-java.sh <image> <binary>" >&2; exit 2; }
image=$1
binary="$(cd "$(dirname "$2")" && pwd)/$(basename "$2")"
fixtures="$(cd "$(dirname "$0")/../.." && pwd)/fast-crap-cli/src/test/resources/php"
dir=$(mktemp -d)
trap 'rm -rf "${dir:?}"' EXIT

cp -R "$fixtures/src" "$dir/src"
mkdir "$dir/build"
sed 's|${root}|/work|g' "$fixtures/clover.xml.template" > "$dir/build/clover.xml"
cp "$binary" "$dir/fast-crap"

code=0
output=$(docker run --rm -v "$dir:/work" -w /work "$image" sh -c \
  'if command -v java; then echo "java is installed in the image"; exit 3; fi
   ./fast-crap --coverage-report build/clover.xml --threshold 5 --html index.html' 2>&1) || code=$?

if [ "$code" -eq 1 ] && grep -qF 'Scored 8 methods: 3 above the threshold (37.5%), highest 50.0, CRAP load 15.2' <<< "$output"; then
  echo "ok   $image: no java, the php-clover run exits 1"
else
  echo "FAIL $image: exit $code"
  echo "$output"
  exit 1
fi
