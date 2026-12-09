# Release Pipeline

- Releases are automatic. Every push to `main` that passes CI and carries a `feat`, `fix`, `perf`,
  `revert` or breaking commit since the last tag is published to Maven Central, committed, tagged
  `v<version>` and given a GitHub release.
- Nobody sets versions or pushes tags by hand; the commit messages decide the version.

## How It Works

### 1. Every push and pull request runs CI

- `.github/workflows/ci.yml`, job **check**:

1. `gitleaks git --redact -v .` over the full git history (the pinned release binary, checked
   against its published checksums) -- the secret scan; any finding fails the job
2. `python3 scripts/check-wiki-docs.py` -- the plan checker
3. `.github/scripts/test-next-version.sh` -- the tests of the version script
4. once `pom.xml` exists: `mvn -B -ntp verify` on JDK 21 (Temurin) -- tests, static analysis,
   coverage -- then `java -jar fast-crap-cli/target/fast-crap-cli-*-all.jar --help`, which proves
   the shaded jar starts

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

- `ci.yml`, job **release**: runs after **check** and **self-score** on a push to `main` only, one at a time
  (`concurrency: release`), never for pull requests. It runs in the GitHub environment `release`,
  which holds the four secrets (see Prerequisites).
- Its checkout keeps no credentials (`persist-credentials: false`); the workflow token reaches only
  the push step.

1. works out the next version; stops here when there is nothing to release
2. fetches `origin/main` and stops with an error when it is no longer the commit being released
   (`$GITHUB_SHA`): a push that landed after this run started
3. `mvn versions:set` to the release version, then
   `mvn -B -ntp -P release deploy -DskipTests -Dinvoker.skip=true -Dcheckstyle.skip -Dpmd.skip -Dspotbugs.skip -Djacoco.skip`:
   sources and Javadoc jars, GPG signatures, upload to the Central Portal, waiting until the
   version is published; the tests and gates are not repeated, the **check** job ran them
4. commits `chore(release): v<version>` as `github-actions[bot]`, tags it `v<version>`, sets the
   next development version `<major>.<minor>.<patch+1>-SNAPSHOT`, commits
   `chore(release): next development version ...` and pushes both commits and the tag to `main`,
   authenticating with the workflow token on that one command line
5. creates the GitHub release with generated notes, naming the Central coordinates and attaching
   `fast-crap-cli-<version>-all.jar`

- Central is published before anything is tagged or pushed: a failed upload leaves `main` as it
  was, and re-running the job starts over cleanly.
- After a release, pull before the next commit: `main` has moved by two commits.
- A push to `main` while a release job runs cannot be released by that job: it would reject the
  final push after Central is published, and a Central version can never be withdrawn. The job
  therefore checks `origin/main` before the deploy and stops with an error; nothing is published.
  The newer push has its own run, which releases both.
- A tag `v<version>` that already exists on another commit stops the job with an error; move or
  delete it, then re-run.
- The `release` profile in the root `pom.xml` holds the signing and publishing configuration; the
  default build never needs credentials.
- Every `uses:` in `ci.yml` is pinned to a full commit SHA with the version in a trailing comment
  (`# vX.Y.Z`); Dependabot (`.github/dependabot.yml`, weekly, `github-actions` ecosystem) opens the
  update pull requests. Its commits are prefixed `ci:`, which is no release.
- `next-version.sh` accepts only `MAJOR.MINOR.PATCH` as the next version and stops with an error
  otherwise: the POM's text never reaches the shell arithmetic or `$GITHUB_OUTPUT` unchecked.

## Prerequisites

### Central Portal

- The namespace `tech.konnek` is verified on the Central Portal before the first release.

### GitHub Actions secrets

- Configure these as **secrets of the environment `release`** (not repository secrets); the release
  job declares `environment: release` and reads them, nothing else does.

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
  1. create the environment `release` and restrict its deployment branches to `main`
  2. move the four secrets above into it and delete any repository-level copies
  3. branch protection for `main`: block force pushes and deletion. Do **not** require pull
     requests: `github-actions[bot]` pushes the two release commits straight to `main`, and a
     rule that blocks that push leaves Central published with nothing tagged
  4. tag rule for `v*`: block updates and deletion, so a published version's tag never moves

## Files

| File | Purpose |
|---|---|
| `.github/workflows/ci.yml` | job `check` on every push and pull request; job `release` on push to `main` |
| `.github/dependabot.yml` | weekly updates of the pinned actions in `ci.yml`, commit prefix `ci` |
| `.github/scripts/next-version.sh` | the next version from the commits since the last tag |
| `.github/scripts/test-next-version.sh` | its tests, run by the `check` job |
| `pom.xml` (profile `release`) | sources, Javadoc, signing and publishing |
