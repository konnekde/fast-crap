#!/usr/bin/env bash
# Tests for next-version.sh: each case builds a throwaway git repository with a minimal pom.xml,
# runs the script and compares what it writes to GITHUB_OUTPUT. Run: .github/scripts/test-next-version.sh
set -euo pipefail

. "$(dirname "$0")/test-lib.sh"
script="$(cd "$(dirname "$0")" && pwd)/next-version.sh"

# Stands in for `mvn help:evaluate -Dexpression=project.version`: the project version of ./pom.xml, or with MVN_EXIT set its error.
cat > "$stubs/mvn" <<'STUB'
#!/usr/bin/env bash
[ "${MVN_EXIT:-0}" -eq 0 ] || { echo '[ERROR] stub failure'; exit "$MVN_EXIT"; }
sed -n 's|.*</artifactId><version>\(.*\)</version><packaging>.*|\1|p' pom.xml
STUB
chmod +x "$stubs/mvn"
export PATH="$stubs:$PATH"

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
outcome() {  # outcome [<GITHUB_OUTPUT file>]: runs the script once, the exit code in $code and what it printed in $message
  code=0
  message=$(GITHUB_OUTPUT="${1:-/dev/null}" "$script" 2>&1) || code=$?
}
unmerged_tag() {  # unmerged_tag <version> [with-release-branch]: tag v<version> on a commit HEAD does not hold, as an unmerged release pull request leaves it
  git tag "v$1" "$(git commit-tree 'HEAD^{tree}' -p HEAD -m "chore(release): v$1")"
  [ "${2:-}" != with-release-branch ] || git update-ref "refs/remotes/origin/release/v$1" "v$1"
}
check() {  # check <name> <expected output>: the run's $code and $message stay for further verdicts
  local out actual; out=$(mktemp)
  outcome "$out"
  actual=$(tr '\n' ' ' < "$out" | sed 's/ $//')
  verdict "$1" "$(yes_if test "$actual" = "$2")" "expected '$2', got '$actual'"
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
verdict "release pull request unmerged: a ::warning:: says it is not merged yet" "$(yes_if grep -qxF '::warning::Release pull request for v0.1.1 is not merged yet: nothing is released until it is.' <<< "$message")"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; unmerged_tag 0.1.1
git update-ref refs/remotes/origin/main "$(git commit-tree 'HEAD^{tree}' -p HEAD -p v0.1.1 -m "Merge pull request")"
check "release pull request merged on origin/main, this run older, its branch deleted: skip" "skip=true"
verdict "release pull request merged on origin/main, this run older: the message says main has moved past this run" "$(yes_if grep -qF 'main has moved past this run (v0.1.1 is merged there): nothing is released here.' <<< "$message")"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; unmerged_tag 0.1.1 with-release-branch
git update-ref refs/remotes/origin/main "$(git commit-tree 'HEAD^{tree}' -p HEAD -p v0.1.1 -m "Merge pull request")"
check "release pull request merged on origin/main, its branch left over: skip" "skip=true"
verdict "release pull request merged on origin/main, its branch left over: main has moved past this run, not a warning" "$(yes_if grep -qF 'main has moved past this run (v0.1.1 is merged there)' <<< "$message")"
verdict "release pull request merged on origin/main, its branch left over: no ::warning::" "$(yes_if test -z "$(grep '^::warning::' <<< "$message")")"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; git tag v0.1.1; git update-ref refs/remotes/origin/release/v0.1.1 v0.1.1; commit "fix: y"
check "release pull request merged, its branch left over, then a fix: patch" "next=0.1.2 snapshot=0.1.3-SNAPSHOT"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; unmerged_tag 0.1.1; commit "feat: y"
outcome
verdict "tag outside main's history without a release branch: error" "$(yes_if test "$code" -eq 1)"
verdict "tag outside main's history without a release branch: the message names the missing release/v0.1.1 branch" "$(yes_if grep -qF 'no release/v0.1.1 branch' <<< "$message")"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; unmerged_tag 0.1.1; commit "feat: y"; git update-ref refs/remotes/origin/main HEAD
outcome
verdict "origin/main without the tag and no release branch: error" "$(yes_if test "$code" -eq 1)"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"; git tag v0.1.1 HEAD~1
outcome
verdict "tag on another commit: error" "$(yes_if test "$code" -eq 1)"
verdict "tag on another commit: the message says it already exists on another commit" "$(yes_if grep -qF 'already exists on another commit' <<< "$message")"

repo 0.1.1-SNAPSHOT; git tag v0.1.0; commit "fix: x"
out=$(mktemp); MVN_EXIT=1 outcome "$out"
verdict "Maven fails: error" "$(yes_if test "$code" -eq 1)"
verdict "Maven fails: the output is Maven's error and nothing else" "$(yes_if test "$message" = '[ERROR] stub failure')" "got '$message'"
verdict "Maven fails: nothing written" "$(yes_if test ! -s "$out")"

# A POM version is attacker-influenced text: bash arithmetic runs the $(...) inside name[...]
# when the name is a variable the script has set (out), and `set -u` only stops it by accident when not (a).
for name in a out; do
  marker="$(mktemp -d)/ran"
  repo "1.0.$name"'[$(touch '"$marker"')]-SNAPSHOT'
  out=$(mktemp)
  outcome "$out"
  if [ "$code" -eq 0 ]; then
    verdict "malformed version ($name[...])" no "expected an error"
  elif [ -e "$marker" ]; then
    verdict "malformed version ($name[...])" no "the command in the version ran"
  elif grep -q . "$out"; then
    verdict "malformed version ($name[...])" no "wrote '$(tr '\n' ' ' < "$out")' to GITHUB_OUTPUT"
  else verdict "malformed POM version ($name[...]): error, nothing executed, nothing written" yes; fi
done

finish
