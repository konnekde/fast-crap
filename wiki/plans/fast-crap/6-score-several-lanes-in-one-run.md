# Slice 6 -- Score a build whose tests run in several lanes or modules in one run

Part of [fast-crap](../fast-crap.md).

A team whose unit tests and integration-test lanes each leave their own `jacoco.exec`, or whose
code is spread over several modules or jars, gets one report over all of it, with a method counted
as covered when any lane ran it.

## The change

- CLI: `--classes` and `--exec` may each be given several times. `--classes` takes a directory or
  a `.jar`.
- Plugin: `classesDirectories` and `execFiles` take several entries.
- `ScoringRequest`'s compact constructor stops limiting each list to one entry.
- `ClassFiles.read` reads jars entry by entry (`java.util.jar.JarFile`), skipping `META-INF/**`,
  `module-info.class` and `package-info.class`; the `location` of a `ClassFile` from a jar is
  `<jar>!/<entry>`.
- `ExecCoverage.load` loads every file into one JaCoCo `ExecFileLoader`, which merges probe hits
  class by class.
- New input errors (exit 2 / build error):

| Situation | Message |
|---|---|
| two coverage files hold the same class with different probe counts | `fast-crap: the coverage files disagree about com.example.Order; they were recorded against different builds` |
| the same class in two class locations | `fast-crap: com.example.Order is in both target/classes and lib/order.jar; give each class once` |

- Plugin: a listed exec file that is missing while at least one other listed file exists is a
  build error (`no coverage file at ...`), as in the CLI; `missingCoverage` applies only when every
  listed exec file is missing.

## The tests that prove it

- `MergedCoverageTest` -- one method half run in lane A and the other half in lane B scores 1.0
  with both exec files and a ratio below 1.0 with either alone.
- `ClassLocationsTest` -- classes from a directory and from a jar built in the test are scored
  together; `META-INF/versions/...` and `module-info.class` in the jar are not read.
- `InvalidInputTest` gains the two rows above.
- `CommandRunTest` gains: `--exec a.exec --exec b.exec` and `--classes dir --classes x.jar` parse
  into one request.
- Invoker project `multi-module` -- two modules, the plugin run once in the second with both
  modules' classes and exec files listed; `verify.groovy` finds methods of both modules in the log.
- Invoker project `one-exec-missing` -- two exec files listed, one absent -> build error.

## How a human sees it working

```text
mvn -B verify
java -jar fast-crap-cli/target/fast-crap-cli-1.0.0-SNAPSHOT-all.jar \
  --classes fast-crap-cli/target/classes --exec fast-crap-cli/target/jacoco.exec \
  --classes fast-crap-maven-plugin/target/classes --exec fast-crap-maven-plugin/target/jacoco.exec \
  --threshold 6
```

The summary counts the methods of both modules, and the HTML page lists `CheckMojo` beside
`BytecodeCrapScoring`. The team sees one score per method, whatever lane ran it.

## Depends on

Slice 1 for scoring; the plugin half reuses slice 2's `CheckMojo` and `PluginRun`.
