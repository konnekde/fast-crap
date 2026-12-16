#!/usr/bin/env bash
# Release dry run: builds the release profile at version 2.0.0 in a throwaway copy of the working tree, with the
# Central upload and the signing switched off, and compares the files of central-bundle.zip to an exact allowlist:
# the jars, POMs, sources, Javadoc and their checksums of the three modules, no native binary. Publishes nothing.
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
copy=$(mktemp -d)
trap 'rm -rf "${copy:?}"' EXIT

expected_listing() {
  local group=tech/konnek/fast-crap file suffix
  for file in fast-crap-parent/2.0.0/fast-crap-parent-2.0.0.pom \
    fast-crap-cli/2.0.0/fast-crap-cli-2.0.0.pom fast-crap-cli/2.0.0/fast-crap-cli-2.0.0{,-all,-sources,-javadoc}.jar \
    fast-crap-maven-plugin/2.0.0/fast-crap-maven-plugin-2.0.0.pom \
    fast-crap-maven-plugin/2.0.0/fast-crap-maven-plugin-2.0.0{,-sources,-javadoc}.jar; do
    for suffix in "" .md5 .sha1 .sha256 .sha512; do echo "$group/$file$suffix"; done
  done | sort
}

(cd "$root" && git ls-files -z --cached --others --exclude-standard | tar --null -T - -cf -) | tar -xf - -C "$copy"
cd "$copy"
mvn -B -ntp -q versions:set -DnewVersion=2.0.0 -DgenerateBackupPoms=false

if mvn -B -ntp -P release help:active-profiles | grep -q ' - native '; then
  echo "release dry run: the native profile is active under -P release" >&2
  exit 1
fi

mvn -B -ntp -P release deploy -DskipUpload=true -Dgpg.skip -Dmaven.install.skip=true -DskipTests -Dinvoker.skip=true \
  -Dcheckstyle.skip -Dpmd.skip -Dspotbugs.skip -Djacoco.skip

unzip -Z1 target/central-publishing/central-bundle.zip | sort > "$copy/listing.txt"
expected_listing > "$copy/expected.txt"
diff "$copy/expected.txt" "$copy/listing.txt" || { echo "release dry run: central-bundle.zip differs from the allowlist (expected -, found +)" >&2; exit 1; }
echo "release dry run: central-bundle.zip holds exactly the $(wc -l < "$copy/expected.txt" | tr -d ' ') allowed files"
