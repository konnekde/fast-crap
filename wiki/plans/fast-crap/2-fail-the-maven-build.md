# Slice 2 -- Fail the Maven build when a method is above the threshold

Part of [fast-crap](../fast-crap.md).

A team whose CI runs `mvn verify` adds the plugin with a threshold, and from then on a change
that adds a complex, untested method turns the build red with the offending methods in the log.

## The change

- New Maven module `fast-crap-maven-plugin` (packaging `maven-plugin`, prefix `fast-crap` from the
  artifact id), listed in the parent `pom.xml`, depending on the plain `fast-crap-cli` jar,
  `maven-plugin-api` 3.9.x and `maven-plugin-annotations` 3.15.1 (both `provided`).
- Package `tech.konnek.fastcrap.modules.maven.internal`:

```java
@Mojo(name = "check", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true)
public class CheckMojo extends AbstractMojo {
    @Parameter(property = "fastcrap.threshold", required = true) private Double threshold;
    @Parameter private List<File> classesDirectories;   // empty -> ${project.build.outputDirectory}
    @Parameter private List<File> execFiles;            // empty -> ${project.build.directory}/jacoco.exec
    @Parameter(property = "fastcrap.missingCoverage", defaultValue = "uncovered")
    private String missingCoverage;                     // parsed ignoring case by PluginRun
    @Parameter(defaultValue = "${project}", readonly = true) private MavenProject project;
    public void execute() throws MojoExecutionException, MojoFailureException;
}
final class PluginRun {
    static Optional<ScoringResult> score(PluginSettings settings, CrapScoring scoring, Log log)
            throws MojoExecutionException;
}
record PluginSettings(MavenProject project, Double threshold, List<File> classesDirectories,
                      List<File> execFiles, String missingCoverage) {}
enum MissingCoverage { UNCOVERED, SKIP;
    static MissingCoverage parse(String value) throws MojoExecutionException; }   // case ignored
```

- Parameters after this slice (later slices add `htmlReport` 3, `jsonReport` 4, `xmlReport` 5,
  `includes`/`excludes` 7, `coverage` 8):

| Parameter | User property | Default |
|---|---|---|
| `threshold` | `fastcrap.threshold` | none, required |
| `classesDirectories` | -- | `${project.build.outputDirectory}` |
| `execFiles` | -- | `${project.build.directory}/jacoco.exec` |
| `missingCoverage` | `fastcrap.missingCoverage` | `uncovered`; or `skip`; case ignored |

- An unknown `missingCoverage` value is a build error:
  `fast-crap: missingCoverage must be uncovered or skip, got 'never'`.
- Call stack (the mojo is the entry point, so it calls the factories):

```diff
+ CheckMojo.execute()
+   PluginRun.score(settings, ScoringFactory.scoring(), getLog()) -> Optional<ScoringResult>
+     project packaging "pom" -> Optional.empty()
+     no .class file under any classes directory -> log.info(...module skipped), Optional.empty()
+     some listed exec files missing, others present -> MojoExecutionException("no coverage file at ...")
+     every exec file missing + SKIP -> log.warn(...module skipped), Optional.empty()
+     every exec file missing + UNCOVERED -> request with empty execFiles: every method 0
+     CrapScoring.score(request)                   // InvalidInput -> MojoExecutionException(message)
+   reports = ReportsFactory.reports(version, Clock.systemDefaultZone())
+   reports.consoleLines(result, files, GATE) -> log.info each line
+   reports.write(result, files)
+   summary.aboveThreshold() > 0 -> throw MojoFailureException("FAILED: 3 methods above the threshold 30.0")
```

- `ReportFiles.projectName` is the Maven `artifactId`. The version is the plugin jar's
  `Implementation-Version`.
- `ModuleRulesTest` copied into `fast-crap-maven-plugin/src/test/java/tech/konnek/fastcrap/`.
- README: a Maven section with the plugin snippet, the parameter table and `mvn verify fast-crap:check`.

## The tests that prove it

- `PluginRunTest` (unit, `PluginSettings` built by hand with a stub `MavenProject`, an in-memory
  fake `CrapScoring`): pom packaging -> empty; a classes directory holding only resources -> empty
  and one info line; missing exec + `skip` -> empty and one warning; missing exec + `SKIP` (upper
  case) behaves the same; missing exec + `uncovered` -> the request has no exec files; unknown
  value -> the build error above; defaults filled from the project's build directories.
- `maven-invoker-plugin` projects in `src/it/`, each a tiny Java 21 project with JaCoCo
  `prepare-agent` and a `verify.groovy` reading `build.log`:
  - `check-passes` -- threshold 30, all low -> `BUILD SUCCESS`, summary line in the log.
  - `check-fails` -- one uncovered complex method -> `BUILD FAILURE`, the method's line and
    `FAILED: 1 methods above the threshold 30.0` in the log.
  - `threshold-missing` -- Maven's required-parameter error names `threshold`.
  - `missing-exec-uncovered` -- no tests -> methods scored with coverage 0.
  - `missing-exec-skip` -- `-Dfastcrap.missingCoverage=skip` -> the warning, `BUILD SUCCESS`.
  - `pom-packaging` -- a parent with modules -> no fast-crap output for the parent.
  - `resources-only` -- a jar module with only resources -> the info line, `BUILD SUCCESS`.
  - `stale-exec` -- classes recompiled after the tests -> build error with the stale message.
  - `one-exec-missing` -- two exec files listed, one absent -> build error naming the absent one.
- `ModuleRulesTest` -- green in the new module.

## How a human sees it working

```text
mvn -B install
cd fast-crap-maven-plugin/src/it/check-fails
mvn verify tech.konnek.fast-crap:fast-crap-maven-plugin:1.0.0-SNAPSHOT:check
```

The log ends with the fast-crap summary, the one method above the threshold, and
`BUILD FAILURE ... FAILED: 1 methods above the threshold 30.0`. Writing a test for that method and
running the same command ends in `BUILD SUCCESS`. The team's CI now stops such a change.

## Depends on

Slice 1: the plugin calls its `scoring` and `reports` modules through `ScoringFactory` and
`ReportsFactory` and adds no scoring logic of its own.
