# Slice 10 -- Add fast-crap to a project from Maven Central

Part of [fast-crap](../fast-crap.md).

A Java developer anywhere adds the plugin coordinates to their `pom.xml`, or downloads the `-all`
jar, without cloning or building fast-crap. Until this slice, fast-crap exists only for whoever
builds it locally.

## The change

- Root `pom.xml`: `<name>`, `<description>`, `<url>`, `<licenses>`, `<developers>`, `<scm>` as
  Maven Central requires them, and a profile `release`: `maven-source-plugin` (sources jar),
  `maven-javadoc-plugin` (Javadoc jar), `maven-gpg-plugin` (signing, passphrase from the
  environment), `org.sonatype.central:central-publishing-maven-plugin` (upload to the Central
  Portal, `autoPublish` true, `waitUntil` published). The default build needs no credentials.
- Published: `fast-crap-parent` (pom), `fast-crap-cli` (plain jar plus the `-all` classifier),
  `fast-crap-maven-plugin`.
- `.github/workflows/release.yml`, as `agents/RELEASE.md` describes it: on push of a tag `v*`,
  JDK 21, import `GPG_PRIVATE_KEY`, `mvn -B verify`, then `mvn -B -Prelease deploy` with
  `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `GPG_PASSPHRASE` from repository secrets;
  then a GitHub release for the tag with generated notes and the `-all` jar attached. The job
  does not run for pull requests.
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

- CI gains a job `release-dry-run` on pull requests that touch `pom.xml` or `release.yml`:
  `mvn -B -Prelease -Dgpg.skip -DskipPublishing verify` (the Central plugin's skip property)
  proves the sources and Javadoc jars build and the pom carries every element Central checks.
- A test in `fast-crap-cli` (`PomMetadataTest`) reads the root `pom.xml` and asserts name,
  description, url, license, developer and scm are present and non-empty.

## How a human sees it working

The maintainer cuts a release as `agents/RELEASE.md` says (version set, commit, tag `v1.0.0`,
push). The `release` workflow turns green; within the Central Portal's publishing time
`https://repo1.maven.org/maven2/tech/konnek/fast-crap/fast-crap-maven-plugin/1.0.0/` lists the
jar, and in a fresh project outside this repository

```text
mvn verify tech.konnek.fast-crap:fast-crap-maven-plugin:1.0.0:check -Dfastcrap.threshold=30
```

downloads the plugin and prints the fast-crap summary. The developer used fast-crap without
building it.

## Depends on

Slice 1 for the artifacts it publishes and slice 2 for the plugin; it adds no behaviour of its own.
