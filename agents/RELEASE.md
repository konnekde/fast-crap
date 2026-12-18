# Release Pipeline

- Releases are automatic. Every push to `main` that passes CI and carries a `feat`, `fix`, `perf`,
  `revert` or breaking commit since the last tag is published to Maven Central, tagged
  `v<version>` and given a GitHub release; its two release commits arrive in `main` through a release
  pull request.
- Nobody sets versions or pushes tags by hand; the commit messages decide the version.

## How It Works

### 1. Every push and pull request runs CI

- `.github/workflows/ci.yml`, job **check**:

1. `gitleaks git --redact -v .` over the full git history (the pinned release binary, checked
   against its published checksums) -- the secret scan; any finding fails the job
2. `python3 scripts/check-wiki-docs.py` -- the plan checker
3. `.github/scripts/test-next-version.sh`, `test-native-asset-name.sh`, `test-release-checksums.sh` and
   `test-release-pr.sh` -- the tests of the version, release asset name, checksum and release pull request scripts;
   they and `test-native-smoke.sh` share `.github/scripts/test-lib.sh`
4. once `pom.xml` exists: `mvn -B -ntp verify` on JDK 21 (Temurin) -- tests, static analysis,
   coverage -- then `java -jar fast-crap-cli/target/fast-crap-cli-*-all.jar --help`, which proves
   the shaded jar starts
5. `.github/scripts/test-native-smoke.sh` -- the tests of the smoke script, with stand-ins for the binary
6. `.github/scripts/release-dry-run.sh` -- the release dry run: `mvn -P release deploy -DskipUpload=true
   -Dgpg.skip` at version 2.0.0 in a throwaway copy of the tree, then the files of `central-bundle.zip`
   compared to an exact allowlist (jars, POMs, sources, Javadoc and their checksums, no native binary);
   nothing is sent to Central

### 1b. Every push and pull request builds the native binary

- `ci.yml`, job **native**, a matrix of `ubuntu-latest` (linux-x64), `macos-15` (macos-arm64) and
  `windows-latest` (windows-x64), each on GraalVM Community 25.3.4.1 (JDK 25.0.4.1). A step downloads the archive from the
  `graal-25.3.4.1` release of `graalvm/graalvm-ce-builds` and checks it against a SHA-256 pinned in the matrix,
  then `actions/setup-java` (`distribution: jdkfile`, pinned by commit SHA) installs it; `setup-graalvm` cannot
  resolve that release. A new GraalVM release means a new tag, archive names and checksums in the matrix.
- Each leg runs `mvn -B -ntp -P native -pl fast-crap-cli package` and then `.github/scripts/native-smoke.sh`:
  the CLI jar and the binary run the same fixtures and must print the same output, write the same
  reports and exit with the same code. The Linux leg runs the tests (they write `target/jacoco.exec`, which
  the self-score row reads) and also runs the binary in pinned `php` and `node` images that have no Java
  (`native-no-java.sh`); the macOS and Windows legs build with `-DskipTests`, the **check** job runs the suite.
- The macOS leg uploads its binary as the artifact `macos-test-binary` (not `native-*`, which the release job
  downloads); the job **native-newest-macos** on `macos-26` downloads it, builds the jar (at the release version when the run releases) on the macOS leg's GraalVM JDK (the same pinned archive and SHA-256) and runs `native-smoke.sh`,
  so the binary built on `macos-15` is proven on the newest macOS. The release job does not wait for it.
- Linux binaries need glibc; Alpine (musl) is not supported.
- The macOS binary ships unsigned; the README names `xattr -d com.apple.quarantine <file>` for a browser download.

### 2. Commit messages decide the version

- Versions follow [Semantic Versioning](https://semver.org/);
  `.github/scripts/next-version.sh` reads the
  [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) since the last `v*` tag:

| Commit | Bump | Example |
|---|---|---|
| `type!:` or `type(scope)!:` (any type), or a `BREAKING CHANGE:` footer | major | 1.2.3 --> 2.0.0 |
| `feat:` or `feat(scope):` | minor | 1.2.3 --> 1.3.0 |
| `fix:`, `perf:` or `revert:` (with or without a scope) | patch | 1.2.3 --> 1.2.4 |
| anything else: `docs:`, `chore:`, `ci:`, `test:`, `refactor:`, `build:`, `style:` | no release | -- |

- The highest bump among the commits wins.
- No release: a version on Central can never be withdrawn, so changes that reach no user publish
  nothing. They ship with the next release that does.
- A breaking change needs the user's explicit confirmation first.
- A commit without a prefix is never counted: write the prefix every time.

### 3. The first release

- No release happens until the root `pom.xml` has a `release` profile (slice 11 of the plan adds
  it); until then the release job skips.
- With no `v*` tag yet, the first release is the POM's version without `-SNAPSHOT`.
- A version raised by hand in the POM (say to `2.0.0-SNAPSHOT`) is never lowered by the script.

### 4. The release job

- `ci.yml`, job **release**: runs after **check**, **self-score** and **native** on a push to `main` only, one at a time
  (`concurrency: release`), never for pull requests.
- Its checkout keeps no credentials (`persist-credentials: false`); the workflow token is `GH_TOKEN` on
  three steps only: the push step, the GitHub release step and the open-pull-request step. `mvn` runs
  without it (`release-pr.sh push` starts it with `env -u GH_TOKEN`), and the push authenticates with
  it on its one command line.
- Its checkout, like the **native** legs', uses `fetch-depth: 0`, which fetches every branch as
  `refs/remotes/origin/*`: `next-version.sh` reads `origin/main` and `origin/release/*` from them.
- Permissions: `contents: write` (branch, tag, release) and `pull-requests: write` (the release pull request).

0. before the job starts, the three **native** legs worked out the same next version, ran
   `mvn versions:set` to it, built and smoke-tested their binary and uploaded it as
   `fast-crap-<version>-linux-x64`, `fast-crap-<version>-macos-arm64` and
   `fast-crap-<version>-windows-x64.exe` (`.github/scripts/native-asset-name.sh`); a failed leg stops the
   release here, before anything is published
1. works out the next version; stops here when there is nothing to release, while a release pull request is
   not merged yet, or when this run is older than a release already merged into `main`
2. fetches `origin/main` and stops with an error when it is no longer the commit being released
   (`$GITHUB_SHA`): a push that landed after this run started
3. downloads the three binaries and checks that the directory holds exactly them, named for this version
   (`.github/scripts/release-checksums.sh --binaries-only`; a failure here publishes nothing), then
   `mvn versions:set` to the release version, then
   `mvn -B -ntp -P release deploy -DskipTests -Dinvoker.skip=true -Dcheckstyle.skip -Dpmd.skip -Dspotbugs.skip -Djacoco.skip`:
   sources and Javadoc jars, GPG signatures, upload to the Central Portal, waiting until the
   version is published; the tests and gates are not repeated, the **check** job ran them. That build also makes
   `fast-crap-cli-<version>-all.jar`; the job copies it next to the binaries and writes `SHA256SUMS` over the four
   files (`.github/scripts/release-checksums.sh`, which stops the job when anything is missing or named for another
   version). The jar exists only after the deploy, so the sums are written after the publish and before the tag
   and the push
   `SHA256SUMS` is also uploaded as a workflow artifact of the release run
4. `.github/scripts/release-pr.sh push`: commits `chore(release): v<version>` as `github-actions[bot]`, tags it
   `v<version>`, sets the next development version `<major>.<minor>.<patch+1>-SNAPSHOT`, commits
   `chore(release): next development version ...`, and pushes branch `release/v<version>` and the tag in one
   `git push --atomic` (both land or neither), authenticating with the workflow token on that one command line
5. creates the GitHub release with generated notes, naming the Central coordinates and attaching
   `fast-crap-cli-<version>-all.jar`, the three native binaries and `SHA256SUMS`
6. `.github/scripts/release-pr.sh open`: opens the pull request `chore(release): v<version>` from the release
   branch into `main` with `gh pr create`; last, so a failure here leaves Central, the tag, the branch and the
   GitHub release in place

- The native binaries are built before Central is published (D188): a failed leg stops the release
  with nothing published, nothing tagged and no release page.
- Central is published before anything is tagged or pushed: a failed upload leaves the remote as it
  was, and re-running the job starts over cleanly.
- The job never pushes to `main`. The release pull request carries the two release commits; once it is
  merged, `main` has moved by those two commits (and the merge commit): pull before the next commit.
- **Merge the release pull request with a merge commit, never squash or rebase.** Tag `v<version>`
  sits on the first release commit; a squash or rebase writes new commits and orphans the tag, and
  `next-version.sh` then stops every later run on it.
- While a release pull request is unmerged, tag `v<version>` is not in `main`'s history, and a later `feat` would
  count the same commits again and publish a higher version. `next-version.sh` therefore looks at every `v*` tag
  outside HEAD's history:
  - `origin/main` holds it (a re-run, or an older run, after the release pull request merged and its branch was
    deleted): the run skips with "main has moved past this run"
  - its `release/v<version>` branch exists: the run skips and prints a `::warning::` that the release pull
    request is not merged yet; nothing is released, the run is green
  - neither (a squashed or rebased release pull request, a rewritten history): an error on every run, the native
    legs included
- A release pull request closed without merging leaves tag `v<version>` and its `release/v<version>` branch: every
  run keeps skipping, with the `::warning::` visible, until the branch is deleted; the tag then makes every run
  fail until it is deleted too, which needs the tag rule's admin bypass.
- Release pull requests run no CI: they are opened with `GITHUB_TOKEN`, and
  [GitHub documents](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/trigger-a-workflow)
  that events triggered by `GITHUB_TOKEN` create no new workflow run. Their content was checked on `main` by the
  run that released it. Add no required status checks to the `main` rule unless release pull requests are
  exempted, or they can never be merged.
- If opening the pull request fails (say the Actions pull request setting is off), Central, the tag, the
  branch and the GitHub release exist: open the pull request by hand from `release/v<version>` into `main`,
  merge it with a merge commit, and do not re-run the job.
- If creating the GitHub release fails, Central, the tag and the branch exist and no pull request is open:
  create the GitHub release by hand (`gh release create v<version>` with the run's `native-*` and `SHA256SUMS`
  artifacts and the `-all` jar from Central; check the downloaded files with `sha256sum -c SHA256SUMS` before
  attaching them), then open the pull request by hand as above. A re-run skips and does neither.
- A push to `main` while a release job runs cannot be released by that job: the release pull request
  would hold a version built without it, and a Central version can never be withdrawn. The job
  therefore checks `origin/main` before the deploy and stops with an error; nothing is published.
  The newer push has its own run, which releases both.
- A tag `v<version>` that is in HEAD's history but not on HEAD stops the job with an error ("already exists on
  another commit"); a tag outside HEAD's history is handled above. Moving or deleting a `v*` tag needs the
  tag rule's admin bypass.
- The `release` profile in the root `pom.xml` holds the signing and publishing configuration; the
  default build never needs credentials.
- Every `uses:` in `ci.yml` is pinned to a full commit SHA with the version in a trailing comment
  (`# vX.Y.Z`); Dependabot (`.github/dependabot.yml`, weekly, `github-actions` ecosystem) opens the
  update pull requests. Its commits are prefixed `ci:`, which is no release.
- Dependabot also opens weekly pull requests for the Maven dependencies and plugins of the reactor
  (`maven` ecosystem). Their commits are prefixed `build:`, which is no release; a bump ships with the
  next `feat:` or `fix:`. The npm test fixtures under `fast-crap-cli/src/test/resources` are not
  updated: their pinned versions produced the recorded coverage reports the tests compare against.
- `next-version.sh` accepts only `MAJOR.MINOR.PATCH` as the next version and stops with an error
  otherwise: the POM's text never reaches the shell arithmetic or `$GITHUB_OUTPUT` unchecked.

### Where each artifact goes

- Java artifacts to Maven Central, everything else to the GitHub release page only.
- Central gets `fast-crap-cli` (and its `-all` jar) and `fast-crap-maven-plugin` with their sources, Javadoc and
  signatures. The `native` profile is never active in the release job's `mvn -P release deploy`, and the binaries
  are not attached to the Maven project, so nothing native reaches Central; the release dry run checks that.
- The GitHub release page gets the `-all` jar, the three binaries and `SHA256SUMS` (a line for each of the four). The Maven parameters
  (`coverageReports`, `sources`, ...) belong to the plugin only: the binary is the CLI and nothing of the plugin.

## Prerequisites

### Central Portal

- The namespace `tech.konnek` is verified on the Central Portal before the first release.

### GitHub Actions secrets

- Shared secrets (repository or organization level), kept that way so other projects release with
  the same Central token and signing key; only the release job reads them.

| Secret | Purpose |
|---|---|
| `CENTRAL_USERNAME` | Central Portal user token: user name |
| `CENTRAL_TOKEN` | Central Portal user token: password |
| `GPG_PRIVATE_KEY` | ASCII-armored signing key |
| `GPG_PASSPHRASE` | passphrase of that key |

- The public half of the signing key is on a public key server (Central checks the signatures
  against it).
- Never print a secret in a workflow step and never write one into the repository.
- The release job runs only on pushes to `main`, so pull requests from forks never see the secrets.

### GitHub settings

- Done by the maintainer in the repository settings, once; nothing in the repository sets them:
  1. a rule on `main` (branch protection or ruleset): pull requests required, force pushes and
     deletion blocked. The release job never pushes to `main`, so the rule is fine
  2. in that rule's pull request requirement: allowed merge methods **merge only**, and **require approval
     of the most recent reviewable push**. Release pull requests need a merge commit. `github-actions[bot]`
     cannot approve its own release pull request; for other pull requests the review rule relies on who holds
     write access, and the last-push approval is defense in depth, since a bot approval can still count on a
     pull request whose last push was by a human
  3. the workflow-permissions setting **Allow GitHub Actions to create and approve pull requests**
     enabled; without it `gh pr create` fails after Central is published and the tag, the branch and the
     GitHub release exist
  4. tag rule for `v*`: block updates and deletion, so a published version's tag never moves
  5. **Automatically delete head branches** enabled: the release branch goes when its pull request is
     merged, and `next-version.sh` then recognizes the merged release by `origin/main` holding its tag
- Release pull requests are reviewed like any other and merged with a merge commit; the rule's required
  approval applies to them too.

## Files

| File | Purpose |
|---|---|
| `.github/workflows/ci.yml` | jobs `check`, `self-score` and `native` on every push and pull request; job `release` on push to `main` |
| `.github/dependabot.yml` | weekly updates of the pinned actions in `ci.yml`, commit prefix `ci` |
| `.github/scripts/next-version.sh` | the next version from the commits since the last tag |
| `.github/scripts/test-next-version.sh` | its tests, run by the `check` job |
| `.github/scripts/test-lib.sh` | the isolated git environment, the `$stubs` scratch directory, `failures`, `verdict`, `yes_if` and `finish`, sourced by every `test-*.sh` |
| `.github/scripts/native-smoke.sh`, `test-native-smoke.sh` | the jar and the binary on the same fixtures, compared; its tests |
| `.github/scripts/native-no-java.sh` | the Linux binary in an image without Java |
| `.github/scripts/native-asset-name.sh`, `test-native-asset-name.sh` | the release asset name per version, OS and arch; its tests |
| `.github/scripts/release-checksums.sh`, `test-release-checksums.sh` | `SHA256SUMS` over the three binaries and the `-all` jar; its tests |
| `.github/scripts/release-pr.sh`, `test-release-pr.sh` | `push` (the release commits, the tag, the release branch) and `open` (the release pull request); its tests, run by the `check` job |
| `.github/scripts/release-dry-run.sh` | the release profile without upload or signing, the bundle compared to an allowlist |
| `pom.xml` (profile `release`) | sources, Javadoc, signing and publishing |
| `fast-crap-cli/pom.xml` (profile `native`) | the native binary `target/fast-crap` (`fast-crap.exe` on Windows); never part of the release deploy |
