#!/usr/bin/env bash
# Tests for next-version.sh: each case builds a throwaway git repository with a minimal pom.xml,
# runs the script and compares what it writes to GITHUB_OUTPUT. Run: .github/scripts/test-next-version.sh
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/next-version.sh"
failures=0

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

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; git tag v0.1.1 HEAD~1
if GITHUB_OUTPUT=/dev/null "$script" > /dev/null 2>&1; then
  echo "FAIL tag elsewhere: expected an error"; failures=$((failures + 1))
else echo "ok   tag on another commit: error"; fi
if grep -q 'unmerged release pull request' <<< "$(GITHUB_OUTPUT=/dev/null "$script" 2>&1 || true)"; then
  echo "ok   tag on another commit: the message names an unmerged release pull request"
else echo "FAIL tag elsewhere: the message does not name an unmerged release pull request"; failures=$((failures + 1)); fi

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

[ "$failures" -eq 0 ] && echo "all passed" || { echo "$failures failed"; exit 1; }
