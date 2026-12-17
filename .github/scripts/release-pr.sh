#!/usr/bin/env bash
# Two steps of a release, split so the pull request is opened last, after the GitHub release exists:
#   push: commits the release version (already set in the working tree), tags it, commits the next development version
#         and pushes branch release/v<next> and tag v<next> in one atomic push, so they land together or not at all
#   open: opens the pull request from that branch into main; it must be merged with a merge commit, or the tag drops
#         out of main's history. main takes no direct push.
# Usage: release-pr.sh push|open <next> <snapshot>
# GH_TOKEN reaches the push command line and gh only (mvn runs without it); GITHUB_REPOSITORY names the repository.
# RELEASE_REMOTE replaces the push URL, for the tests. Tests: .github/scripts/test-release-pr.sh
set -euo pipefail

usage() { echo "usage: release-pr.sh push|open <next> <snapshot>" >&2; exit 1; }

[ $# -eq 3 ] || usage
subcommand=$1
next=$2
snapshot=$3
tag="v$next"
branch="release/$tag"
release_subject="chore(release): $tag"

push() {
  local remote=${RELEASE_REMOTE:-https://x-access-token:${GH_TOKEN}@github.com/${GITHUB_REPOSITORY}.git}
  git config user.name 'github-actions[bot]'
  git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
  git commit -am "$release_subject"
  git tag "$tag"
  env -u GH_TOKEN mvn -B -ntp -q versions:set -DnewVersion="$snapshot" -DgenerateBackupPoms=false
  git commit -am "chore(release): next development version $snapshot"
  git push --atomic "$remote" "HEAD:refs/heads/$branch" "$tag"
}

open() {
  gh pr create --base main --head "$branch" --title "$release_subject" \
    --body "Release $tag and the next development version $snapshot. Merge with a merge commit, never squash or rebase: tag $tag sits on the first commit and must stay in main's history, or every later release run stops on it."
}

case "$subcommand" in
  push) push ;;
  open) open ;;
  *) usage ;;
esac
