#!/usr/bin/env bash
# Tests for next-version.sh: each case builds a throwaway git repository with a minimal pom.xml,
# runs the script and compares what it writes to GITHUB_OUTPUT. Run: .github/scripts/test-next-version.sh
set -euo pipefail

. "$(dirname "$0")/test-lib.sh"
script="$(cd "$(dirname "$0")" && pwd)/next-version.sh"

repo() {  # repo <pom version> [no-release-profile]: fresh repository in a temp dir, cwd moved into it
  cd "$(mktemp -d)"
  git init -q -b main
  git config user.name test; git config user.email test@example.invalid
  if [ -n "$1" ]; then
    printf '<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>t</artifactId><version>%s</version><packaging>pom</packaging>%s</project>\n' \
      "$1" "$([ "${2:-}" = no-release-profile ] || echo '<profiles><profile><id>release</id></profile></profiles>')" > pom.xml
    git add pom.xml
  fi
  git commit -q --allow-empty -m "chore: start"
}
commit() { git commit -q --allow-empty -m "$1"; }
run() { out=$(mktemp); GITHUB_OUTPUT="$out" "$script" > /dev/null; tr '\n' ' ' < "$out" | sed 's/ $//'; }
unmerged_tag() {  # unmerged_tag <version> [with-release-branch]: tag v<version> on a commit HEAD does not hold, as an unmerged release pull request leaves it
  git tag "v$1" "$(git commit-tree 'HEAD^{tree}' -p HEAD -m "chore(release): v$1")"
  [ "${2:-}" != with-release-branch ] || git update-ref "refs/remotes/origin/release/v$1" "v$1"
}
check() {  # check <name> <expected output>
  local actual; actual=$(run)
  if [ "$actual" = "$2" ]; then echo "ok   $1"; else echo "FAIL $1: expected '$2', got '$actual'"; failures=$((failures + 1)); fi
}

repo "";                                                  check "no pom.xml yet: skip" "skip=true"
repo 1.0.0-SNAPSHOT no-release-profile; commit "feat: x"; check "no release profile yet: skip" "skip=true"
repo 0.1.0-SNAPSHOT;                                      check "first release: the POM's version" "next=0.1.0 snapshot=0.1.1-SNAPSHOT"
repo 0.1.1-SNAPSHOT; git tag v0.1.0;                      check "nothing since the tag: skip" "skip=true"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "docs: typo"; check "only docs: skip" "skip=true"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x";     check "fix: patch" "next=0.1.1 snapshot=0.1.2-SNAPSHOT"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "perf(scoring): x"; check "perf with scope: patch" "next=0.1.1 snapshot=0.1.2-SNAPSHOT"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "revert: x";  check "revert: patch" "next=0.1.1 snapshot=0.1.2-SNAPSHOT"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: a"; commit "feat: b"; check "feat beats fix: minor" "next=0.2.0 snapshot=0.2.1-SNAPSHOT"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "feat!: b";   check "feat!: major" "next=1.0.0 snapshot=1.0.1-SNAPSHOT"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "refactor(cli)!: b"; check "any type with !: major" "next=1.0.0 snapshot=1.0.1-SNAPSHOT"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; git commit -q --allow-empty -m "fix: a" -m "BREAKING CHANGE: flags renamed"; check "BREAKING CHANGE footer: major" "next=1.0.0 snapshot=1.0.1-SNAPSHOT"
repo 0.5.0-SNAPSHOT; git tag v0.1.0; commit "fix: x";     check "POM raised by hand is never lowered" "next=0.5.0 snapshot=0.5.1-SNAPSHOT"
repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; git tag v0.1.1; check "tag already on HEAD: skip" "skip=true"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; unmerged_tag 0.1.1 with-release-branch; commit "feat: y"
check "release pull request unmerged, then a feat: skip, nothing released" "skip=true"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; unmerged_tag 0.1.1 with-release-branch
check "release pull request unmerged, nothing since: skip" "skip=true"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; unmerged_tag 0.1.1; commit "feat: y"
code=0; message=$(GITHUB_OUTPUT=/dev/null "$script" 2>&1) || code=$?
verdict "tag outside main's history without a release branch: error" "$(yes_if test "$code" -eq 1)"
verdict "tag outside main's history without a release branch: the message names the missing release/v0.1.1 branch" "$(yes_if grep -qF 'no release/v0.1.1 branch' <<< "$message")"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; git tag v0.1.1 HEAD~1
code=0; message=$(GITHUB_OUTPUT=/dev/null "$script" 2>&1) || code=$?
verdict "tag on another commit: error" "$(yes_if test "$code" -eq 1)"
verdict "tag on another commit: the message names the tag rule's admin bypass" "$(yes_if grep -qF "admin bypass" <<< "$message")"

# A POM version is attacker-influenced text: bash arithmetic runs the $(...) inside name[...]
# when the name is a variable the script has set (out), and `set -u` only stops it by accident when not (a).
for name in a out; do
  marker="$(mktemp -d)/ran"
  repo "1.0.$name"'[$(touch '"$marker"')]-SNAPSHOT'
  out=$(mktemp)
  if GITHUB_OUTPUT="$out" "$script" > /dev/null 2>&1; then
    echo "FAIL malformed version ($name[...]): expected an error"; failures=$((failures + 1))
  elif [ -e "$marker" ]; then
    echo "FAIL malformed version ($name[...]): the command in the version ran"; failures=$((failures + 1))
  elif grep -q . "$out"; then
    echo "FAIL malformed version ($name[...]): wrote '$(tr '\n' ' ' < "$out")' to GITHUB_OUTPUT"; failures=$((failures + 1))
  else echo "ok   malformed POM version ($name[...]): error, nothing executed, nothing written"; fi
done

finish
