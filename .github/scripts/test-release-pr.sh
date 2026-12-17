#!/usr/bin/env bash
# Tests for release-pr.sh: each case builds a work clone with a local bare repository as the remote, puts stand-ins
# for mvn and gh first on the PATH, runs the script and inspects the remote. Run: .github/scripts/test-release-pr.sh
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/release-pr.sh"
failures=0
stubs=$(mktemp -d)
trap 'rm -rf "${stubs:?}"' EXIT

cat > "$stubs/mvn" <<'STUB'
#!/usr/bin/env bash
echo "snapshot" >> pom.xml
STUB
cat > "$stubs/gh" <<'STUB'
#!/usr/bin/env bash
echo "$@" >> "$GH_CALLS"
STUB
chmod +x "$stubs/mvn" "$stubs/gh"
export GH_CALLS="$stubs/gh-calls"

setup() {  # setup: a bare remote holding main, and a work clone of it with the release version set but uncommitted
  rm -f "$GH_CALLS"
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
run() { PATH="$stubs:$PATH" "$script" 1.0.1 1.0.2-SNAPSHOT "$remote"; }
verdict() {  # verdict <name> <condition result>
  if [ "$2" = yes ]; then echo "ok   $1"; else echo "FAIL $1"; failures=$((failures + 1)); fi
}
yes_if() { if "$@"; then echo yes; else echo no; fi; }
remote_has() { git --git-dir="$remote" rev-parse -q --verify "$1" > /dev/null; }

setup
main_before=$(git --git-dir="$remote" rev-parse refs/heads/main)
run > /dev/null 2>&1
verdict "release: the remote gets branch release/v1.0.1" "$(yes_if remote_has refs/heads/release/v1.0.1)"
verdict "release: the remote gets tag v1.0.1" "$(yes_if remote_has refs/tags/v1.0.1)"
verdict "release: the remote's main is unchanged" "$(yes_if test "$(git --git-dir="$remote" rev-parse refs/heads/main)" = "$main_before")"
verdict "release: the tag is the release commit, one before the branch tip" "$(yes_if test "$(git --git-dir="$remote" rev-parse refs/tags/v1.0.1)" = "$(git --git-dir="$remote" rev-parse refs/heads/release/v1.0.1~1)")"
verdict "release: the tag commit is the release version" "$(yes_if test "$(git --git-dir="$remote" show refs/tags/v1.0.1:pom.xml)" = 1.0.1)"
verdict "release: gh opens a pull request into main from the release branch" "$(yes_if grep -q -- 'pr create --base main --head release/v1.0.1 --title chore(release): v1.0.1' "$GH_CALLS")"
verdict "release: the pull request body says to merge with a merge commit" "$(yes_if grep -qi 'merge commit' "$GH_CALLS")"

setup
printf '#!/usr/bin/env bash\ncase "$1" in refs/heads/release/*) exit 1;; esac\n' > "$remote/hooks/update"
chmod +x "$remote/hooks/update"
git --git-dir="$remote" config core.hooksPath "$remote/hooks"
verdict "branch rejected: the script fails" "$(yes_if test "$(run > /dev/null 2>&1; echo $?)" -ne 0)"
verdict "branch rejected: the remote has no tag v1.0.1" "$(yes_if test ! "$(remote_has refs/tags/v1.0.1 && echo present)")"
verdict "branch rejected: gh is not called" "$(yes_if test ! -e "$GH_CALLS")"

[ "$failures" -eq 0 ] && echo "all passed" || { echo "$failures failed"; exit 1; }
