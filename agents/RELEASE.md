# Release Pipeline

- A release is a Git tag. Pushing a tag `v<version>` runs a GitHub Actions workflow that builds the
  tagged commit and publishes the modules to Maven Central.
- Every push and pull request runs the normal CI workflow, which executes `mvn verify`.

## How It Works

### 1. Push triggers CI

- Every push and pull request runs `.github/workflows/ci.yml`:

1. **build** -- `mvn -B verify` on JDK 21 (tests, static analysis, coverage), then
   `python3 scripts/check-wiki-docs.py` and a `java -jar ...-all.jar --help` smoke test
2. **self-score** -- fast-crap scores its own modules at threshold 6
- No deployment happens on a branch push.

### 2. Commit messages decide the version

- Versions follow [Semantic Versioning](https://semver.org/); the next version is chosen from the
  [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) since the last tag:

| Commit prefix | Bump type | Example |
|---|---|---|
| `feat:` or `feat(scope):` | minor | 0.1.0 --> 0.2.0 |
| `fix:`, `refactor:`, `chore:`, `docs:`, `perf:`, `style:`, `test:`, `build:`, `ci:` | patch | 0.1.0 --> 0.1.1 |
| `BREAKING:` or `BREAKING(scope):` | major | 0.1.0 --> 1.0.0 |

- A commit whose first line carries none of these prefixes would never be counted: write the prefix
  every time.
- `BREAKING:` needs the user's explicit confirmation first.

### 3. Cut the release

1. On `main`, with a green CI run, set the release version in all `pom.xml` files:
   `mvn versions:set -DnewVersion=<version> -DgenerateBackupPoms=false`.
2. Commit with the message `chore: release <version>`.
3. Tag it: `git tag v<version>`.
4. Set the next development version (`<version+patch>-SNAPSHOT`) the same way and commit it as
   `chore: next development iteration <next>-SNAPSHOT`.
5. Push the branch and the tag.

- Only the user cuts a release; never tag on your own.

### 4. The tag triggers the publish

- `.github/workflows/release.yml` runs on `push` of tags matching `v*`:

1. checks out the tag, runs `mvn -B verify`
2. runs `mvn -B -Prelease deploy`, which attaches sources and Javadoc jars, signs every artifact
   with GPG, and uploads the library module and the Maven plugin module to Maven Central
3. creates a GitHub release for the tag with the generated notes

- The `release` profile in the root `pom.xml` holds the signing and publishing configuration; the
  default build never needs credentials.

## Prerequisites

### GitHub Actions secrets

- Configure these as **repository secrets**; the release workflow reads them and nothing else does.

| Secret | Purpose | Used by |
|---|---|---|
| `MAVEN_CENTRAL_USERNAME` | Central Portal token user name | release workflow |
| `MAVEN_CENTRAL_PASSWORD` | Central Portal token password | release workflow |
| `GPG_PRIVATE_KEY` | ASCII-armored signing key | release workflow |
| `GPG_PASSPHRASE` | passphrase of that key | release workflow |

- Never print a secret in a workflow step and never write one into the repository.
- The release workflow does not run for pull requests from forks, so these secrets are never exposed
  to them.

## Files

| File | Purpose |
|---|---|
| `.github/workflows/ci.yml` | `mvn verify` on every push and pull request |
| `.github/workflows/release.yml` | publish to Maven Central when a `v*` tag is pushed |
| `pom.xml` (profile `release`) | sources, Javadoc, signing and publishing |
