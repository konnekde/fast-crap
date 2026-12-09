# Inner modules

- **An inner module is a package hierarchy inside one jar.** It shows the rest of the code one public
  package and hides everything else.
- This file describes the **target structure**: where each kind of class lives, and which package may name
  which. fast-crap starts with no legacy code, so the structure holds from the first commit.
- Java cannot keep these rules on its own. A sub-package has no special access to its parent
  ([JLS 7.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-7.html)), so a class in
  `reports.internal` that `reports.internal.html` implements has to be `public`. A tool keeps the rules, not
  the compiler: see [Enforcement](#enforcement).

## Words used here

| Word | Means | Example |
|---|---|---|
| base package | the root every package sits under | `tech.konnek.fastcrap` |
| utility package | a package under the base package that is not a module | `tech.konnek.fastcrap.utils` |
| module | a direct sub-package of `tech.konnek.fastcrap.modules` | `tech.konnek.fastcrap.modules.scoring` |
| submodule | a module inside a module, same shape | `tech.konnek.fastcrap.modules.reports.sonar` (an illustration, see below) |
| neighbour | a module with the same parent | `scoring` and `reports`; `reports.html` and `reports.sonar` |
| public package | the module's own package: what other modules may name | `tech.konnek.fastcrap.modules.scoring` |
| `plugin` package | the ports a module's children plug into | `tech.konnek.fastcrap.modules.reports.plugin` |
| `internal` package | everything the module hides | `tech.konnek.fastcrap.modules.scoring.internal` |
| port | an interface declared by the side that needs something, implemented by the side that has it; it needs two production implementations | `ReportFile` in `reports.internal` |
| adapter package | a sub-package of `internal` for one technology or format, implementing ports | `reports.internal.html`, `reports.internal.json` |

Below, package names are written relative to `tech.konnek.fastcrap` where that is clearer: `modules.scoring`.

## The layout

```
tech.konnek.fastcrap
├── utils                                  utility package: no module, no domain concept (only if one is needed)
└── modules                                every direct child is a module
    ├── scoring                            module (artifact fast-crap-cli)
    │   ├── CrapScoring.java                   public interface: the only public type doing I/O
    │   ├── ScoringRequest.java                DTO (record)
    │   ├── ScoringResult.java                 DTO (record)
    │   ├── MethodScore.java                   DTO (record, validates itself)
    │   ├── MethodId.java                      typed ID (record)
    │   ├── CoverageKind.java                  enum a public signature names
    │   ├── InvalidInput.java                  exception that is part of the interface
    │   ├── ScoringFactory.java                factory: ships without a container
    │   └── internal
    │       ├── BytecodeCrapScoring.java           implements CrapScoring
    │       ├── ClassFiles.java                    reads .class files; one implementation, no port
    │       ├── Complexity.java                    ASM walk; one implementation, no port
    │       ├── ExecCoverage.java                  JaCoCo analysis; one implementation, no port
    │       └── Crap.java                          the formula, pure
    ├── reports                            module, neighbour of scoring (artifact fast-crap-cli)
    │   ├── Reports.java                       public interface: console lines, write the files
    │   ├── ReportFiles.java                   DTO (record): which files to write
    │   ├── ReportsFactory.java                factory
    │   └── internal
    │       ├── FileReports.java                   implements Reports, uses every ReportFile
    │       ├── ConsoleSummary.java
    │       ├── ReportFile.java                    port: three production implementations
    │       ├── html                               adapter
    │       │   └── HtmlReportFile.java                implements ReportFile
    │       ├── json                               adapter
    │       │   └── JsonReportFile.java
    │       └── xml                                adapter
    │           └── Crap4jXmlReportFile.java
    ├── cli                                module (artifact fast-crap-cli)
    │   ├── FastCrapCommand.java                   public: main(String[]); names scoring and reports
    │   └── internal
    │       ├── Arguments.java
    │       ├── UsageException.java
    │       └── CommandRun.java
    └── maven                              module (artifact fast-crap-maven-plugin)
        └── internal
            ├── CheckMojo.java                     carries @Mojo, so it sits in internal
            └── ReportMojo.java
```

- **Artifacts.** `scoring`, `reports` and `cli` are packaged in the `fast-crap-cli` jar; `maven` is packaged in
  `fast-crap-maven-plugin`, which depends on `fast-crap-cli` and names only the public packages of `scoring`
  and `reports`. Each artifact has its own `ModuleRulesTest`.
- **No port where nothing stands in.** ASM and JaCoCo each have one implementation, so `scoring.internal`
  holds the classes directly. `reports.internal` has a port because three formats really are three
  implementations.

## Utility packages

- **Any module may name any utility package.** A utility package is plumbing every module shares.
- **A utility package never names anything under `tech.konnek.fastcrap.modules`.** It belongs to no module, so
  it can't know one.
- **A utility package holds no domain concept.** The moment it gets one (a `MethodId`, a threshold), it is a
  module and moves under `tech.konnek.fastcrap.modules`.
- fast-crap needs none to begin with; do not create one speculatively.

## The public package

- **The public package is the whole of what another module may know.** Everything in it is there because a
  public signature needs it:
  - **Interfaces** other modules call: `CrapScoring`, `Reports`.
  - **DTOs**: records that carry data. A record may check its own invariants in its compact constructor
    (not null, a format, a range: `0 <= coverage <= 1`), and nothing more.
  - **Exposed domain classes**: interfaces that hide their implementation. See below.
  - **Typed IDs, enums and constants** the interfaces name: `MethodId`, `CoverageKind`.
  - **Exceptions** the interfaces throw: `InvalidInput`.
  - **A factory**, because every fast-crap module ships as a plain jar. See
    [Building the implementations](#building-the-implementations).
- **A module interface takes DTOs, typed IDs, enums and plain JDK values, and returns those or exposed
  domain classes.**
- **The public package never names its own `internal`.** The factory is the one exception.
- **The public package carries no framework annotation.** No Maven (`@Mojo`, `@Parameter`), JSON or other
  framework annotation on any type in it; those belong on the implementations in `internal` and its
  adapters. This is why the mojos live in `maven.internal`.

### DTO, exposed domain class, module interface

Three kinds of public type, told apart by what they may do:

| Kind | Shape | Behaviour | I/O (file, network) |
|---|---|---|---|
| DTO | record | none beyond validating itself | never |
| Exposed domain class | interface | domain logic computed only from the data it holds | never |
| Module interface | interface | the module's actions | yes: the only public type that does I/O |

- **An exposed domain object never reaches outside itself.** It is handed over already loaded. Anything that
  has to read or write goes on the module interface.
- Why: an object that loads lazily
  ([Fowler, Lazy Load](https://martinfowler.com/eaaCatalog/lazyLoad.html)) hides latency and can fail halfway
  where the caller can't see it coming
  ([Waldo et al.](https://waldo.scholars.harvard.edu/publications/note-distributed-computing)).

Scoring a build, with the I/O on the module interface:

```java
package tech.konnek.fastcrap.modules.scoring;

public interface CrapScoring {

    /** Reads .class and jacoco.exec files. Throws {@link InvalidInput} when an input is missing or stale. */
    ScoringResult score(ScoringRequest request) throws InvalidInput;
}
```

```java
package tech.konnek.fastcrap.modules.scoring;

public record MethodScore(MethodId id, int complexity, double coverage, double crap,
                          double crapLoad, boolean aboveThreshold) {

    public MethodScore {
        Objects.requireNonNull(id, "id");
        if (coverage < 0 || coverage > 1) {
            throw new IllegalArgumentException("coverage is a ratio between 0 and 1");
        }
    }
}
```

- A draft `MethodScore.reload()` that re-read the `.exec` file on first call is the shape this rule forbids:
  the caller holding a `MethodScore` couldn't tell a getter from a file read.

## The `internal` package

- **Everything the module hides lives in `internal`.** No class outside the module, and that includes its
  own submodules, may name `internal` or anything under it.
- **The domain classes live directly in `internal`.** There is no `internal.domain`: `internal` *is* the
  domain, plus the classes implementing the public interfaces.
- **One adapter package per technology or format the module talks to**: `internal.html`, `internal.json`,
  `internal.xml`. Name it after the technology, never after a layer (`service`, `impl`). An adapter package
  holds an adapter only where something else could stand in for it: see
  [A port needs two implementations](#a-port-needs-two-implementations).
- **Adapters point at `internal`, never the other way.**
  - An adapter may name `internal` and the module's public package.
  - `internal` never names an adapter. Where the domain needs something that two production classes provide,
    it declares a **port** in `internal` and the adapters implement it. Where one class provides it, there is
    no port: see below. (The factory builds the adapters and passes them in.)
  - An adapter never names another adapter. `internal.html` reaching into `internal.json` is two adapters
    coupled behind the domain's back.
  - An adapter sees what `internal` sees, so an adapter may name a neighbour's public package where the
    domain could.

### A port needs two implementations

- **A port in `internal` has at least two production implementations.** An interface declared in an `internal`
  package, that one class implements and that nothing outside its own module names, is indirection: the one
  caller could hold the class.
  - A test fake (`InMemory<Port>`) is not a second implementation. Only classes in main sources count.
  - Not covered: an annotation, a sealed type, an interface with no implementing class, an interface with two
    or more, and an interface annotated `@FunctionalInterface`, which is implemented by lambdas the compiled
    classes do not show.
- **With one implementation, delete the interface and use the class.** That is why `scoring.internal` holds
  `ClassFiles`, `Complexity` and `ExecCoverage` as plain classes: ASM and JaCoCo have one implementation each.
- **Where a seam is really wanted, publish the interface at the module root.** That is the answer when the one
  implementation has to stay in its adapter package: another adapter calls it (an adapter never names another).
  The signature then names only root types.

```java
package tech.konnek.fastcrap.modules.reports.internal;

/** Port: one report file format. Declared here, implemented in html, json and xml. */
public interface ReportFile {

    void write(ScoringResult result, Path file) throws IOException;
}
```

```java
package tech.konnek.fastcrap.modules.reports.internal;

final class FileReports implements Reports {

    private final ReportFile html;
    private final ReportFile json;
    private final ReportFile xml;

    FileReports(ReportFile html, ReportFile json, ReportFile xml) {
        this.html = html;
        this.json = json;
        this.xml = xml;
    }

    @Override
    public void write(ScoringResult result, ReportFiles files) throws IOException {
        // each Optional<Path> in files picks the matching ReportFile
    }
}
```

```java
package tech.konnek.fastcrap.modules.reports.internal.html;

public final class HtmlReportFile implements ReportFile {

    @Override
    public void write(ScoringResult result, Path file) throws IOException {
        // the only class that knows what the HTML report looks like
    }
}
```

## Submodules

- **A submodule is a module inside a module, with the same shape**: public package, optional `plugin`,
  `internal` with its adapters.
- **It sits beside the parent's `internal`, not inside it**: `reports.sonar`, never
  `reports.internal.sonar`. So `internal` and `plugin` can't be module names.
- **Three levels at most**: module, submodule, sub-submodule. Only modules count as levels: `internal`,
  `plugin` and adapter packages don't.

### Children are plugins

- **A parent never names a child.** `reports` works the same whether `sonar` exists or not.
- **What a parent needs from its children, it declares as a port in its `plugin` package.** A child
  implements it, and the parent's factory is handed every implementation.
- **Only the module's own children may name its `plugin` package.** Neighbours see the public package and
  nothing else, so `cli` can't plug into `reports`.

Illustration only, nothing like it exists yet: if the three built-in formats were joined by a SonarQube
generic-issue format shipped as its own submodule, it would plug in like this.

```java
package tech.konnek.fastcrap.modules.reports.plugin;

public interface ReportFormat {

    String name();

    void write(ScoringResult result, Path file) throws IOException;
}
```

```java
package tech.konnek.fastcrap.modules.reports.sonar.internal;

final class SonarReportFormat implements ReportFormat {

    @Override
    public String name() {
        return "sonar";
    }

    @Override
    public void write(ScoringResult result, Path file) throws IOException {
        // writes the scores as SonarQube generic issues
    }
}
```

`reports.sonar` publishes a factory returning its `ReportFormat`; the application wiring (the CLI's
`FastCrapCommand`) hands it to `ReportsFactory.reports(extraFormats)`. `reports` never names `sonar`.

## Who may name what

**Between modules**: read "anywhere in X" as X's public package, `plugin`, `internal` and adapters alike.

| From anywhere in | May name | Must never name |
|---|---|---|
| a utility package | other utility packages | anything under `tech.konnek.fastcrap.modules` |
| `reports` (a module) | utility packages; `scoring`'s public package | another module's `internal` or `plugin`; any submodule (`reports.sonar`) |
| `scoring` (a module) | utility packages | `reports`, `cli`, `maven`: scoring is named by them, never the other way |
| `cli`, `maven` (application modules) | utility packages; the public packages of `scoring` and `reports` | any `internal` of another module |
| `reports.sonar` (a submodule, illustration) | utility packages; every ancestor's public package (`reports`); its parent's `plugin` (`reports.plugin`); its neighbours' public packages | its parent's `internal`; its parent's neighbours (`scoring`): what it needs from them, `reports` passes in or re-exposes |

**Inside a module**:

| Package | May name | Must never name |
|---|---|---|
| `reports` (public) | its own types; whatever the module may name outside | `reports.internal` and below (only the factory may) |
| `reports.plugin` | `reports` | `reports.internal` |
| `reports.internal` | `reports`; its own `plugin` | its adapters (`reports.internal.html`) |
| `reports.internal.html` (an adapter) | `reports.internal`; `reports`; whatever `reports.internal` may name | another adapter (`reports.internal.json`) |

**One way only.** Neighbours never name each other both ways: `reports` names `scoring`, so nothing in
`scoring` names `reports`. Break a would-be cycle by moving the shared concept up into the common parent, or
turn one direction around with a port.

## Events

- fast-crap has no event bus. A module is reached through its interface; if one direction of a would-be
  cycle needs turning around, use a port.

## Building the implementations

- **There is no container. Every module publishes a factory** in its public package.
  - The factory is the only class outside `internal` that may call a constructor in `internal`.
  - Those constructors have to be `public` for the factory to reach them, so the checks in
    [Enforcement](#enforcement), not the compiler, keep every other caller out.
- The entry points (`cli`'s `main`, the Mojos) are the only places that call factories.

```java
package tech.konnek.fastcrap.modules.reports;

public final class ReportsFactory {

    private ReportsFactory() {
    }

    public static Reports reports(String version, Clock clock) {
        return new FileReports(List.of(new HtmlReportFile(), new JsonReportFile(),
                new Crap4jXmlReportFile(clock)), new ConsoleSummary(version));
    }
}
```

## Testing a module

- **Every module has unit tests that drive it as a black box.** A test names only the module's public
  package, with two exceptions:
  - it may construct the implementations from `internal`, to build the module under test;
  - it may replace a port that is hard to test with a hand-written in-memory fake, named `InMemory<Port>`; a
    class with no port is replaced by an `InMemory<Class>` that extends it.
- **Ports need no tests of their own, as a rule.** The end-to-end tests (the CLI against fixture classes, the
  plugin integration projects) already run every adapter for real.
- Plain JUnit 5; see [`UNIT_TEST.md`](UNIT_TEST.md).

```java
package tech.konnek.fastcrap.modules.reports.internal;

class FileReportsTest {

    private final InMemoryReportFile html = new InMemoryReportFile();

    private final Reports reports = new FileReports(html, new InMemoryReportFile(), new InMemoryReportFile());

    @Test
    void the_html_file_is_written_only_when_asked_for() throws IOException {
        reports.write(aResult(), new ReportFiles(Optional.of(Path.of("a.html")), Optional.empty(), Optional.empty()));

        assertEquals(List.of(Path.of("a.html")), html.written());
    }

    @Test
    void no_file_is_written_when_none_is_asked_for() throws IOException {
        reports.write(aResult(), new ReportFiles(Optional.empty(), Optional.empty(), Optional.empty()));

        assertEquals(List.of(), html.written());
    }
}
```

```java
package tech.konnek.fastcrap.modules.reports.internal;

class InMemoryReportFile implements ReportFile {

    private final List<Path> written = new ArrayList<>();

    List<Path> written() {
        return written;
    }

    @Override
    public void write(ScoringResult result, Path file) {
        written.add(file);
    }
}
```

- The test sits in `reports.internal` only because that is where the constructor of `FileReports` is
  visible. What it calls is `Reports`, and what it asserts on is what the fake was handed.

## Enforcement

- **`ModuleRulesTest` (ArchUnit 1.4.1) checks the rules on every test run**, over the compiled main classes.
  Each Maven module has its own, in `src/test/java/tech/konnek/fastcrap/ModuleRulesTest.java`.
- **Every rule is a failing test from the first commit.** There is no legacy code, so there is no violations
  report, no rule registry and no warning severity: a violation fails the build.
- The rules it holds: utility packages name no module; the public package is framework-free; `internal` is
  named only from inside its module; adapters point at `internal` and never at each other; a port in
  `internal` has two production implementations; at most three module levels; a parent never names a child;
  only a module's children name its `plugin`; neighbours name each other one way only; and every
  package under `modules` follows the layout above.
- **Three rules stay by eye**, since the compiled classes don't show them: an exposed domain class or DTO
  doing I/O, a unit test naming `internal` for more than construction and fakes, and a type placed in the
  public package that no public signature needs.

## How to tell you have broken it

Read a file's imports before its body. Each of these is a violation:

1. Anything outside a module importing its `internal`, including that module's own submodules.
2. `internal` importing one of its adapters, or one adapter importing another.
3. A parent importing one of its children.
4. A neighbour importing a module's `plugin`, or a grandchild importing its grandparent's `plugin`.
5. A submodule importing a module outside its own family (parent's neighbours, cousins).
6. Two neighbours importing each other (`scoring` importing `reports`).
7. An exposed domain class or a DTO with a field or call that reaches a file or the network.
8. A utility package importing anything under `tech.konnek.fastcrap.modules`.
9. A module four levels deep.
10. A Maven, JSON or other framework annotation on a type in a public package.
11. A module unit test naming an `internal` type for anything but constructing an implementation or faking a
    port.
12. `fast-crap-maven-plugin` importing ASM or JaCoCo, or an `internal` type of `scoring`.

## How this compares to others

| Decision here | Matches | Differs |
|---|---|---|
| The base package is the API; sub-packages are hidden | [Spring Modulith](https://docs.spring.io/spring-modulith/reference/fundamentals.html); [Hombergs](https://reflectoring.io/java-components-clean-boundaries/); [Simon Brown](https://simonbrown.je/modular-monolith) | -- |
| An explicit `internal` package | the JDK ([JEP 260](https://openjdk.org/jeps/260)); [Eclipse](https://wiki.eclipse.org/Naming_Conventions); Hombergs | Spring Modulith hides every sub-package, named `internal` or not |
| `modules` as a marker package | .NET modular monoliths ([Grzybek](https://github.com/kgrzybek/modular-monolith-with-ddd)) | Spring Modulith puts modules directly under the application package |
| Modules named after the domain | [Evans' DDD Reference](https://domainlanguage.com/wp-content/uploads/2016/05/DDD_Reference_2015-03.pdf): "names that become part of the ubiquitous language" | -- |
| Children are plugins; a parent never names a child | Spring Modulith's `spi` named interface | Spring Modulith's nested modules and Hombergs run it the other way: the parent uses its children |
| Exposed domain classes do no I/O | [Vernon](https://www.dddcommunity.org/wp-content/uploads/files/pdf_articles/Vernon_2011_2.pdf): hold other aggregates by ID, resolve dependencies before calling the model | -- |
| Ports in `internal`, adapters implement them | [Hombergs' BuckPal](https://github.com/thombergs/buckpal); Grzybek | a port needs two production implementations: BuckPal's one-implementation ports are deleted here |
| No cycles, test-enforced | [Spring Modulith verification](https://docs.spring.io/spring-modulith/reference/verification.html); [ArchUnit](https://www.archunit.org/userguide/html/000_Index.html) | -- |
| Three levels at most | no published source found | -- |
