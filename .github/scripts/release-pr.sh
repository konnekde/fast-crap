#!/usr/bin/env bash
# Commits the release version (already set in the working tree), tags it, commits the next development version and
# opens a pull request into main: branch release/v<next> and tag v<next> are pushed in one atomic push, so they land
# together or not at all. main takes no direct push; the pull request must be merged with a merge commit, or the tag
# drops out of main's history.
# Usage: release-pr.sh <next> <snapshot> <remote url>; gh authenticates through GH_TOKEN.
# Tests: .github/scripts/test-release-pr.sh
set -euo pipefail

[ $# -eq 3 ] || { echo "usage: release-pr.sh <next> <snapshot> <remote url>" >&2; exit 1; }
next=$1
snapshot=$2
remote=$3

git config user.name 'github-actions[bot]'
git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
git commit -am "chore(release): v$next"
git tag "v$next"
mvn -B -ntp -q versions:set -DnewVersion="$snapshot" -DgenerateBackupPoms=false
git commit -am "chore(release): next development version $snapshot"
git push --atomic "$remote" "HEAD:refs/heads/release/v$next" "v$next"
gh pr create --base main --head "release/v$next" --title "chore(release): v$next" \
  --body "Release v$next and the next development version $snapshot. Merge with a merge commit, never squash or rebase: tag v$next sits on the first commit and must stay in main's history, or every later release run stops on it."
