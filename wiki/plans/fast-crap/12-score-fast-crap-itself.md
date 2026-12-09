# Slice 12 -- Keep fast-crap's own code under the threshold

Part of [fast-crap](../fast-crap.md).

This is the one slice whose use case is the maintainers' rather than a user's: a pull request to
fast-crap that adds a method scoring above 6 fails CI, so fast-crap holds itself to the bar it
sells.

## The change

- `.github/workflows/ci.yml` gains a job `self-score` after `build`:

```text
mvn -B install
mvn -B tech.konnek.fast-crap:fast-crap-maven-plugin:${VERSION}:check -Dfastcrap.threshold=6
```

  `VERSION` is read with `mvn help:evaluate -Dexpression=project.version -q -DforceStdout`. The
  plugin is invoked by its full coordinates from the command line, so no `pom.xml` of the reactor
  declares it: a plugin used inside its own reactor would make Maven see a cycle
  (`fast-crap-cli` -> plugin -> `fast-crap-cli`). The parent pom (packaging `pom`) is skipped by
  the plugin itself; each module's `target/jacoco.exec` comes from the `install` run's tests.
- The job uploads `*/target/reports/fast-crap/index.html` as a build artifact named
  `fast-crap-report`, so a failing run can be read without rebuilding.
- `agents/PROCESS.md` gets one line: "CI scores
  fast-crap with fast-crap at threshold 6; a method above 6 fails the pull request."
- Every method above 6 at the time this slice lands is brought under it in the same slice (tests
  first, simplification second), so the job starts green.

## The tests that prove it

- The `self-score` job itself: green on the slice's pull request.
- A throwaway commit on the slice's pull request adding an untested method with four `if`s
  (complexity 5, coverage 0 -> CRAP 30) turns the job red with that method in the log; the commit
  is reverted before merge. The pull request description records both run links.

## How a human sees it working

Open any pull request's checks on GitHub: `self-score` lists fast-crap's methods, the summary line
`... 0 above the threshold ...`, and `BUILD SUCCESS`; the `fast-crap-report` artifact opens as the
HTML page. A maintainer's pull request that adds a complex untested method is stopped before it
merges.

## Depends on

Slice 2 for the `check` goal it runs and slice 3 for the HTML page it uploads.
