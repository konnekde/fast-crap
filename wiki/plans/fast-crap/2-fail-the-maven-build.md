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
    @Parameter(property = "fastcrap.missingCoverage", defaultValue = "UNCOVERED")
    private MissingCoverage missingCoverage;
    @Parameter(property = "fastcrap.skip", defaultValue = "false") private boolean skip;
    @Parameter(defaultValue = "${project}", readonly = true) private MavenProject project;
    public void execute() throws MojoExecutionException, MojoFailureException;
}
final class PluginRun {
    static Optional<ScoringResult> score(PluginSettings settings, Log log) throws MojoExecutionException;
}
record PluginSettings(MavenProject project, Double threshold, List<File> classesDirectories,
                      List<File> execFiles, MissingCoverage missingCoverage) {}
enum MissingCoverage { UNCOVERED, SKIP }
```

- Parameters after this slice (later slices add `htmlReport` 3, `jsonReport` 4, `xmlReport` 5,
  `includes`/`excludes` 7, `coverage` 8; the lists hold one entry until slice 6):

| Parameter | User property | Default |
|---|---|---|
| `threshold` | `fastcrap.threshold` | none, required |
| `classesDirectories` | -- | `${project.build.outputDirectory}` |
| `execFiles` | -- | `${project.build.directory}/jacoco.exec` |
| `missingCoverage` | `fastcrap.missingCoverage` | `uncovered`; or `skip` |
| `skip` | `fastcrap.skip` | `false` |

- Call stack:

```diff
+ CheckMojo.execute()
+   skip -> log "fast-crap: skipped", return
+   PluginRun.score(settings, log) -> Optional<ScoringResult>
+     project packaging "pom" -> Optional.empty()
+     classes directory missing -> log.info(...module skipped), Optional.empty()
+     exec file missing + SKIP -> log.warn(...module skipped), Optional.empty()
+     exec file missing + UNCOVERED -> score with no coverage file: every method 0
+     ScoringFactory.scoring().score(request)      // InvalidInput -> MojoExecutionException(message)
+   ReportsFactory.reports().consoleLines(result) -> log.info each line
+   summary.aboveThreshold() > 0 -> throw MojoFailureException("3 methods above the CRAP threshold 30.0")
```

- `scoring` gains one thing: `ScoringRequest` with an empty `execFiles` list means "no coverage",
  every method scores coverage 0. The CLI keeps requiring `--exec`; only the plugin builds such a
  request.
- A module whose classes directory does not exist (resources only) is skipped with
  `[INFO] fast-crap: no classes in target/classes; module skipped`.
- `ModuleRulesTest` copied into `fast-crap-maven-plugin/src/test/java/tech/konnek/fastcrap/`.
- README: a Maven section with the plugin snippet, the parameter table and `mvn verify fast-crap:check`.

## The tests that prove it

- `PluginRunTest` (unit, `PluginSettings` built by hand with a stub `MavenProject`): pom packaging
  -> empty; missing classes directory -> empty and one info line; missing exec + `SKIP` -> empty and one warning; missing exec + `UNCOVERED` -> every
  method coverage 0; defaults filled from the project's build directories.
- `maven-invoker-plugin` projects in `src/it/`, each a tiny Java 21 project with JaCoCo
  `prepare-agent` and a `verify.groovy` reading `build.log`:
  - `check-passes` -- threshold 30, all low -> `BUILD SUCCESS`, summary line in the log.
  - `check-fails` -- one uncovered complex method -> `BUILD FAILURE`, the method's line and
    "1 methods above the CRAP threshold" in the log.
  - `threshold-missing` -- Maven's required-parameter error names `threshold`.
  - `missing-exec-uncovered` -- no tests -> methods scored with coverage 0.
  - `missing-exec-skip` -- `-Dfastcrap.missingCoverage=skip` -> the warning, `BUILD SUCCESS`.
  - `pom-packaging` -- a parent with modules -> no fast-crap output for the parent.
  - `resources-only` -- a jar module without classes -> the info line, `BUILD SUCCESS`.
  - `stale-exec` -- classes recompiled after the tests -> build error with the stale message.
- `ModuleRulesTest` -- green in the new module.

## How a human sees it working

```text
mvn -B install
cd fast-crap-maven-plugin/src/it/check-fails
mvn verify tech.konnek.fast-crap:fast-crap-maven-plugin:1.0.0-SNAPSHOT:check
```

The log ends with the fast-crap summary, the one method above the threshold, and
`BUILD FAILURE ... 1 methods above the CRAP threshold 30.0`. Writing a test for that method and
running the same command ends in `BUILD SUCCESS`. The team's CI now stops such a change.

## Depends on

Slice 1: the plugin calls its `scoring` and `reports` modules through `ScoringFactory` and
`ReportsFactory` and adds no scoring logic of its own.
