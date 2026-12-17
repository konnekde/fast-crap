#!/usr/bin/env bash
# Works out the next release from the conventional commits since the last v* tag (semver):
#   - no pom.xml, or no release profile in it   -> no release (the build is not publishable yet)
#   - a v* tag outside HEAD's history           -> no release when origin/main holds it (this run is older) or while its
#                                                  release/<tag> branch exists (pull request unmerged, with a warning), else an error
#   - no tag yet                                -> the POM's version without -SNAPSHOT
#   - a breaking commit (type!: or BREAKING CHANGE) -> major + 1
#   - feat                                      -> minor + 1
#   - fix, perf or revert                       -> patch + 1
#   - anything else (docs, ci, chore, test, ...) -> no release: a Central version can never be withdrawn
# Writes skip=true, or next=<version> and snapshot=<next development version>, to $GITHUB_OUTPUT.
# Tests: .github/scripts/test-next-version.sh
set -euo pipefail

out=${GITHUB_OUTPUT:-/dev/stdout}
skip() { echo "$1"; echo "skip=true" >> "$out"; exit 0; }

[ -f pom.xml ] || skip "No pom.xml yet: nothing to release."
grep -q '<id>release</id>' pom.xml || skip "pom.xml has no release profile yet: nothing to release."

# A tag outside HEAD's history is merged on origin/main already (this run is older than its release pull request), or its
# release/<tag> branch exists (the pull request is not merged yet: until it is, nothing more is released, or the same
# commits would be counted again), or it is an orphan. A tag merged on main ends the run, whatever another tag's branch says.
main_ref=$(git rev-parse -q --verify refs/remotes/origin/main || true)
merged_on_main() { [ -n "$main_ref" ] && git merge-base --is-ancestor "refs/tags/$1" refs/remotes/origin/main; }
unmerged_tag=
for tag in $(git tag --list 'v[0-9]*' --no-merged HEAD); do
  if merged_on_main "$tag"; then
    skip "main has moved past this run ($tag is merged there): nothing is released here."
  fi
  if git rev-parse -q --verify "refs/remotes/origin/release/$tag" > /dev/null; then unmerged_tag=$tag; continue; fi
  echo "::error::Tag $tag is not in main's history and there is no release/$tag branch: an orphan, left by a squashed or rebased release pull request or a rewritten history. Moving or deleting a v* tag needs the tag rule's admin bypass."
  exit 1
done
if [ -n "$unmerged_tag" ]; then
  unmerged_message="Release pull request for $unmerged_tag is not merged yet: nothing is released until it is."
  echo "::warning::$unmerged_message"
  skip "$unmerged_message"
fi

# Maven's error goes to the log, not into the variable the caller assigns.
current=$(mvn -B -q help:evaluate -Dexpression=project.version -DforceStdout) \
  || { echo "$current" >&2; exit 1; }
last_tag=$(git describe --tags --abbrev=0 --match 'v[0-9]*' 2>/dev/null || true)

if [ -z "$last_tag" ]; then
  next=${current%-SNAPSHOT}
else
  [ -n "$(git rev-list "$last_tag"..HEAD)" ] || skip "Nothing since $last_tag."
  log=$(git log --format='%s%n%b' "$last_tag"..HEAD)
  IFS=. read -r major minor patch <<< "${last_tag#v}"
  if grep -qE '^[a-z]+(\(.+\))?!:|^BREAKING CHANGE' <<< "$log"; then
    next="$((major + 1)).0.0"
  elif grep -qE '^feat(\(.+\))?:' <<< "$log"; then
    next="$major.$((minor + 1)).0"
  elif grep -qE '^(fix|perf|revert)(\(.+\))?:' <<< "$log"; then
    next="$major.$minor.$((patch + 1))"
  else
    skip "No feat, fix, perf, revert or breaking change since $last_tag: nothing to release."
  fi
  # A version already raised by hand in the POM is never lowered.
  next=$(printf '%s\n' "$next" "${current%-SNAPSHOT}" | sort -V | tail -n 1)
fi

# The POM's text reaches the arithmetic and $GITHUB_OUTPUT below: nothing but plain semver may pass.
if ! [[ $next =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "::error::Next version '$next' is not MAJOR.MINOR.PATCH; fix the version in pom.xml."
  exit 1
fi

# A tag outside HEAD's history is handled above; one inside it but not on HEAD is never retagged.
if git rev-parse -q --verify "refs/tags/v$next" > /dev/null; then
  if [ "$(git rev-parse "v$next^{commit}")" = "$(git rev-parse HEAD)" ]; then
    skip "v$next already tags HEAD."
  fi
  echo "::error::Tag v$next already exists on another commit. Moving or deleting a v* tag needs the tag rule's admin bypass."
  exit 1
fi

IFS=. read -r nmajor nminor npatch <<< "$next"
echo "Releasing $next (last tag: ${last_tag:-none}, POM: $current)"
echo "next=$next" >> "$out"
echo "snapshot=$nmajor.$nminor.$((npatch + 1))-SNAPSHOT" >> "$out"
