# Slice 7 -- Leave packages or classes out of the score

Part of [fast-crap](../fast-crap.md).

A team whose build contains code it does not own or does not want gated (generated clients whose
`@Generated` annotation the compiler drops, a vendored package, a demo package) leaves those
classes out, so they neither fail the build nor fill the report.

## The change

- CLI: `--include <glob>` and `--exclude <glob>`, each repeatable. Plugin: `includes` and
  `excludes`, lists of the same globs.
- `ClassFilter` gets its meaning, implemented in `scoring.internal.ClassPatterns`:

```java
final class ClassPatterns {
    static boolean accepts(ClassFilter filter, String className);   // className: com.example.Order$Line
}
```

- Globs match the fully qualified class name with dots: `*` any characters except `.`, `**` any
  characters including `.`, `?` one character except `.`. A nested class is matched by its binary
  name (`com.example.Order$Line`), so `com.example.Order*` covers `Order` and its nested classes.
- A class is scored when the include list is empty or one include matches, and no exclude matches.
- Filtered-out classes are not read at all: no version check, no stale check, no coverage lookup.
- When the filter leaves nothing, the existing "no methods to score in <paths>" error applies.
- A glob that is empty or contains `/` is an input error:
  `fast-crap: --exclude 'com/example' is not a class pattern; write packages with dots, e.g. com.example.**`.
- The console header names the filter when one is set: `filter: include com.example.**, exclude **.generated.**`.

## The tests that prove it

- `ClassPatternsTest` -- rows `(includes, excludes, className) -> accepted`:
  `([], [], a.B) -> true`; `([com.example.**], [], com.example.x.Y) -> true`;
  `([com.example.*], [], com.example.x.Y) -> false`; `([], [**.generated.**], a.generated.B) -> false`;
  `([], [com.example.Order*], com.example.Order$Line) -> false`; `([a.?], [], a.BC) -> false`.
- `FilteredScoringTest` -- an excluded class compiled with `--release 17` does not trigger the
  version error; an excluded recompiled class does not trigger the stale error.
- `InvalidInputTest` gains the bad-pattern row and "everything excluded".
- `ConsoleSummaryTest` gains the header line with a filter.
- Invoker project `excludes` -- the one failing class excluded -> `BUILD SUCCESS`.

## How a human sees it working

```text
java -jar fast-crap-cli/target/fast-crap-cli-1.0.0-SNAPSHOT-all.jar \
  --classes fast-crap-cli/target/classes --exec fast-crap-cli/target/jacoco.exec \
  --threshold 6 --exclude 'tech.konnek.fastcrap.modules.cli.**'
```

The summary counts fewer methods and no `cli` method appears in the console or the HTML page. The
team's build now gates only the code it chose.

## Depends on

Slice 1 for scoring and the `ClassFilter` record it already passes through; the plugin half reuses
slice 2's `CheckMojo`.
