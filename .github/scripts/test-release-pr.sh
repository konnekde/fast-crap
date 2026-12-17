#!/usr/bin/env bash
# Tests for release-pr.sh: each case builds a work clone with a local bare repository as the remote, puts stand-ins
# for mvn and gh first on the PATH, runs the script and inspects the remote. Run: .github/scripts/test-release-pr.sh
set -euo pipefail

. "$(dirname "$0")/test-lib.sh"
unset RELEASE_REMOTE
here="$(cd "$(dirname "$0")" && pwd)"
script="$here/release-pr.sh"
next_version_script="$here/next-version.sh"
bot_author='github-actions[bot] <41898282+github-actions[bot]@users.noreply.github.com>'

cat > "$stubs/mvn" <<'STUB'
#!/usr/bin/env bash
echo "${GH_TOKEN-unset}" > "$MVN_TOKEN_SEEN"
[ "${MVN_EXIT:-0}" -eq 0 ] || exit "$MVN_EXIT"
for arg; do case "$arg" in -DnewVersion=*) echo "${arg#-DnewVersion=}" > pom.xml;; esac; done
STUB
cat > "$stubs/gh" <<'STUB'
#!/usr/bin/env bash
echo "${GH_TOKEN-unset}" > "$GH_TOKEN_SEEN"
printf '[%s]' "$@" >> "$GH_CALLS"
echo >> "$GH_CALLS"
STUB
chmod +x "$stubs/mvn" "$stubs/gh"
export GH_CALLS="$stubs/gh-calls" GH_TOKEN_SEEN="$stubs/gh-token-seen" MVN_TOKEN_SEEN="$stubs/mvn-token-seen" GH_TOKEN=secret-token

setup() {  # setup: a bare remote holding main, and a work clone of it with the release version set but uncommitted
  rm -f "$GH_CALLS" "$GH_TOKEN_SEEN" "$MVN_TOKEN_SEEN"
  remote=$(mktemp -d -p "$stubs")
  git init -q --bare -b main "$remote"
  work=$(mktemp -d -p "$stubs")
  git clone -q "$remote" "$work" 2> /dev/null
  cd "$work"
  git config user.name test; git config user.email test@example.invalid
  echo "1.0.1-SNAPSHOT" > pom.xml
  git add pom.xml; git commit -q -m "chore: start"; git push -q origin HEAD:main
  echo "1.0.1" > pom.xml
}
run() {  # run <arguments...>: the exit code in $code, the output in $stubs/out; RELEASE_REMOTE= in front leaves the script its own URL
  code=0
  PATH="$stubs:$PATH" RELEASE_REMOTE="${RELEASE_REMOTE-$remote}" "$script" "$@" > "$stubs/out" 2>&1 || code=$?
}
check() {  # check <name> <condition result>: the verdict, and the script's output when it fails
  verdict "$1" "$2"
  [ "$2" = yes ] || cat "$stubs/out"
}
remote_has() { git --git-dir="$remote" rev-parse -q --verify "$1" > /dev/null; }
remote_lacks() { ! remote_has "$1"; }
remote_rev() { git --git-dir="$remote" rev-parse "$1"; }
remote_subject() { git --git-dir="$remote" log -1 --format=%s "$1"; }
remote_pom() { git --git-dir="$remote" show "$1:pom.xml"; }
remote_author() { git --git-dir="$remote" log -1 --format='%an <%ae>' "$1"; }

setup
main_before=$(remote_rev refs/heads/main)
run push 1.0.1 1.0.2-SNAPSHOT
check "push: exit 0" "$(yes_if test "$code" -eq 0)"
check "push: the remote gets branch release/v1.0.1" "$(yes_if remote_has refs/heads/release/v1.0.1)"
check "push: the remote gets tag v1.0.1" "$(yes_if remote_has refs/tags/v1.0.1)"
check "push: the remote's main is unchanged" "$(yes_if test "$(remote_rev refs/heads/main)" = "$main_before")"
check "push: the branch tip is the next development version commit" "$(yes_if test "$(remote_subject refs/heads/release/v1.0.1)" = "chore(release): next development version 1.0.2-SNAPSHOT")"
check "push: the branch tip holds the snapshot version" "$(yes_if test "$(remote_pom refs/heads/release/v1.0.1)" = 1.0.2-SNAPSHOT)"
check "push: the tag is the release commit, one before the branch tip" "$(yes_if test "$(remote_rev refs/tags/v1.0.1)" = "$(remote_rev refs/heads/release/v1.0.1~1)")"
check "push: the release commit has the release subject" "$(yes_if test "$(remote_subject refs/heads/release/v1.0.1~1)" = "chore(release): v1.0.1")"
check "push: the release commit holds the release version" "$(yes_if test "$(remote_pom refs/tags/v1.0.1)" = 1.0.1)"
check "push: the release commits sit on the remote's main" "$(yes_if test "$(remote_rev refs/heads/release/v1.0.1~2)" = "$main_before")"
check "push: the release commit is authored by github-actions[bot]" "$(yes_if test "$(remote_author refs/tags/v1.0.1)" = "$bot_author")"
check "push: the development version commit is authored by github-actions[bot]" "$(yes_if test "$(remote_author refs/heads/release/v1.0.1)" = "$bot_author")"
check "push: mvn runs without the token" "$(yes_if test "$(cat "$MVN_TOKEN_SEEN")" = unset)"
check "push: gh is not called" "$(yes_if test ! -e "$GH_CALLS")"

setup
RELEASE_REMOTE= GITHUB_REPOSITORY=owner/repo GIT_CONFIG_COUNT=2 \
  GIT_CONFIG_KEY_0="url.$remote.insteadOf" GIT_CONFIG_VALUE_0=https://x-access-token:secret-token@github.com/owner/repo.git \
  GIT_CONFIG_KEY_1=protocol.https.allow GIT_CONFIG_VALUE_1=never \
  run push 1.0.1 1.0.2-SNAPSHOT
check "no RELEASE_REMOTE: exit 0, so the URL was the one with the token" "$(yes_if test "$code" -eq 0)"
check "no RELEASE_REMOTE: the push goes to the repository's URL with the token" "$(yes_if remote_has refs/tags/v1.0.1)"

setup
run push 1.0.1 1.0.2-SNAPSHOT
clone=$(mktemp -d -p "$stubs")
git clone -q "$remote" "$clone" 2> /dev/null
cd "$clone"
echo '<id>release</id>' > pom.xml
GITHUB_OUTPUT="$stubs/next-version-output" PATH="$stubs:$PATH" "$next_version_script" > "$stubs/out" 2>&1 || true
check "branch contract: next-version.sh in a clone of the remote skips" "$(yes_if grep -qx skip=true "$stubs/next-version-output")"
check "branch contract: next-version.sh names the unmerged release pull request of v1.0.1" "$(yes_if grep -qF 'Release pull request for v1.0.1 is not merged yet' "$stubs/out")"

setup
printf '#!/usr/bin/env bash\ncase "$1" in refs/heads/release/*) exit 1;; esac\n' > "$remote/hooks/update"
chmod +x "$remote/hooks/update"
run push 1.0.1 1.0.2-SNAPSHOT
check "branch rejected: the script fails" "$(yes_if test "$code" -ne 0)"
check "branch rejected: the script got as far as the push, the local tag exists" "$(yes_if test -n "$(git tag --list v1.0.1)")"
check "branch rejected: the script got as far as the push, the last commit is the development version" "$(yes_if test "$(git log -1 --format=%s)" = "chore(release): next development version 1.0.2-SNAPSHOT")"
check "branch rejected: the remote has no tag v1.0.1" "$(yes_if remote_lacks refs/tags/v1.0.1)"
check "branch rejected: gh is not called" "$(yes_if test ! -e "$GH_CALLS")"

setup
MVN_EXIT=1 run push 1.0.1 1.0.2-SNAPSHOT
check "mvn fails: the script fails" "$(yes_if test "$code" -ne 0)"
check "mvn fails: the remote has no branch release/v1.0.1" "$(yes_if remote_lacks refs/heads/release/v1.0.1)"
check "mvn fails: the remote has no tag v1.0.1" "$(yes_if remote_lacks refs/tags/v1.0.1)"

setup
run open 1.0.1 1.0.2-SNAPSHOT
check "open: exit 0" "$(yes_if test "$code" -eq 0)"
check "open: gh creates a pull request into main" "$(yes_if grep -qF '[pr][create]' "$GH_CALLS")"
check "open: the pull request base is main" "$(yes_if grep -qF '[--base][main]' "$GH_CALLS")"
check "open: the pull request head is the release branch" "$(yes_if grep -qF '[--head][release/v1.0.1]' "$GH_CALLS")"
check "open: the pull request title is the release subject" "$(yes_if grep -qF '[--title][chore(release): v1.0.1]' "$GH_CALLS")"
check "open: the pull request body says to merge with a merge commit" "$(yes_if grep -qiF 'merge commit' "$GH_CALLS")"
check "open: gh gets the token" "$(yes_if test "$(cat "$GH_TOKEN_SEEN")" = secret-token)"
check "open: nothing is pushed" "$(yes_if remote_lacks refs/heads/release/v1.0.1)"

setup
run
check "no arguments: exit 1" "$(yes_if test "$code" -eq 1)"
check "no arguments: the usage on the output" "$(yes_if grep -q '^usage:' "$stubs/out")"
run frobnicate 1.0.1 1.0.2-SNAPSHOT
check "unknown subcommand: exit 1" "$(yes_if test "$code" -eq 1)"
check "unknown subcommand: gh is not called" "$(yes_if test ! -e "$GH_CALLS")"

finish
