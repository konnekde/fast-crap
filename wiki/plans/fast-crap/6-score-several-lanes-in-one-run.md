# Slice 6 -- Score a build whose tests run in several lanes or modules in one run

Part of [fast-crap](../fast-crap.md).

A team whose unit tests and integration-test lanes each leave their own `jacoco.exec`, or whose
code is spread over several modules or jars, gets one report over all of it, with a method counted
as covered when any lane ran it.

## The change

- Several `--classes` and `--exec` values, and several `classesDirectories` and `execFiles`
  entries, already reach `ScoringRequest` since slices 1 and 2. This slice makes such runs
  trustworthy and adds jars: `--classes` and `classesDirectories` take a `.jar` too.
- `ClassFiles.read` reads jars entry by entry (`java.util.jar.JarFile`), skipping `META-INF/**`,
  `module-info.class` and `package-info.class`; the `location` of a `ClassFile` from a jar is
  `<jar>!/<entry>`.
- `ExecCoverage.load` loads every file into one JaCoCo `ExecFileLoader`, which merges probe hits
  per class id. JaCoCo keeps two ids of one class name side by side without complaint, so after
  loading `ExecCoverage` groups `getExecutionDataStore().getContents()` by class name; a name with
  more than one id is the "coverage files disagree" error.
- `ClassFiles.read` keeps a map from class name to location; a name seen twice is the "in both"
  error.
- New input errors (exit 2 / build error):

| Situation | Message |
|---|---|
| the coverage files hold one class name under two class ids | `fast-crap: the coverage files disagree about com.example.Order; they were recorded against different builds` |
| the same class in two class locations | `fast-crap: com.example.Order is in both target/classes and lib/order.jar; give each class once` |

## The tests that prove it

- `MergedCoverageTest` -- one method half run in lane A and the other half in lane B scores 1.0
  with both exec files and a ratio below 1.0 with either alone.
- `ClassLocationsTest` -- classes from a directory and from a jar built in the test are scored
  together; `META-INF/versions/...` and `module-info.class` in the jar are not read.
- `InvalidInputTest` gains the two rows above; the "disagree" row uses two exec files recorded
  from two compilations of the same class.
- `CommandRunTest` gains: `--classes dir --classes x.jar` parse into one request.
- Invoker project `multi-module` -- two modules, the plugin run once in the second with both
  modules' classes and exec files listed; `verify.groovy` finds methods of both modules in the log.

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
