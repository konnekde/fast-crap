# Slice 11 -- Add fast-crap to a project from Maven Central

Part of [fast-crap](../fast-crap.md).

A Java developer anywhere adds the plugin coordinates to their `pom.xml`, or downloads the `-all`
jar, without cloning or building fast-crap. Until this slice, fast-crap exists only for whoever
builds it locally.

## The change

- Root `pom.xml`: `<name>`, `<description>`, `<url>`, `<licenses>`, `<developers>`, `<scm>` as
  Maven Central requires them, and a profile `release`: `maven-source-plugin` (sources jar),
  `maven-javadoc-plugin` (Javadoc jar), `maven-gpg-plugin` (signing, passphrase from the
  environment), `org.sonatype.central:central-publishing-maven-plugin` 0.12.0 (upload to the Central
  Portal, `autoPublish` true, `waitUntil` published). The default build needs no credentials.
- Published: `fast-crap-parent` (pom), `fast-crap-cli` (plain jar plus the `-all` classifier),
  `fast-crap-maven-plugin`.
- No workflow change: the `release` job of `.github/workflows/ci.yml` (see `agents/RELEASE.md`)
  skips while the root `pom.xml` has no `release` profile. Adding the profile in this slice
  turns it on: the slice's `feat:` commit on `main` releases the POM's version, `1.0.0`
  (`CENTRAL_USERNAME`, `CENTRAL_TOKEN`, `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE` from repository
  secrets; a GitHub release with generated notes and the `-all` jar attached).
- README: installation from Maven Central (plugin snippet with the released version) and the
  download link of the `-all` jar from the GitHub release.
- License: Apache-2.0. A `LICENSE` file with its text at the repository root, the
  `<licenses>` entry pointing at `https://www.apache.org/licenses/LICENSE-2.0.txt`.
- `<url>` and `<scm>` point at the repository on GitHub under its organization; `<developers>`
  names the organization's account and contact address. These three pom elements and the
  coordinates are the only places the organization's name appears.
- Before the first release the maintainer verifies the namespace `tech.konnek` on the Central
  Portal and stores the four secrets; the plan cannot do either.

## The tests that prove it

- The release job's first real run, on the push that adds the profile, is the test: Central's validation of the
  pom, signatures, sources and Javadoc happens only during the real upload, so no earlier job can
  check it. A failed validation fails the workflow with Central's reason; the fix is a new patch
  release.
- The normal `ci.yml` run keeps proving the artifacts build (`mvn -B verify`).

## How a human sees it working

The maintainer pushes this slice's `feat:` commit to `main`. The `release` job turns green,
`main` gains the commits `chore(release): v1.0.0` and the next `-SNAPSHOT`, and the tag `v1.0.0`; within the Central Portal's publishing time
`https://repo1.maven.org/maven2/tech/konnek/fast-crap/fast-crap-maven-plugin/1.0.0/` lists the
jar, and in a fresh project outside this repository

```text
mvn verify tech.konnek.fast-crap:fast-crap-maven-plugin:1.0.0:check -Dfastcrap.threshold=30
```

downloads the plugin and prints the fast-crap summary. The developer used fast-crap without
building it.

## Depends on

Slice 1 for the artifacts it publishes and slice 2 for the plugin; it adds no behaviour of its own.
