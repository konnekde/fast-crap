# Unit Tests

- What a unit test is here, what it may touch, and what it asserts. How many lines a test may cost
  follows [`TEST_CONDENSING.md`](TEST_CONDENSING.md).
- Tests are plain JUnit 5 (`org.junit.jupiter`). There is no application container and no framework
  test runner: a test constructs its subject with `new`.

## What a unit test is

- A test class that starts no external process and needs no network. Tests that run a whole Maven
  build against a sample project (`maven-invoker`, a test that shells out) are integration tests,
  named `*IT` and run by `maven-failsafe-plugin` in `mvn verify`.
- It captures the **behaviour of a module** -- what a caller of the module can observe -- not how one
  class inside it is built.
- **Test the behaviour.** A unit test that still passes after the module's internals are rewritten,
  and fails when its observable behaviour changes, is the goal. One that breaks on a pure refactoring
  tests the wrong thing.

## A module is reached through its contract

- **A module is a package under `tech.konnek.fastcrap.modules`** (`scoring`, `reports`, `cli`, `maven`);
  its layout is in [`MODULES.md`](MODULES.md#testing-a-module). **The module's own package is the
  contract**: its public interfaces and records are how other code uses it (`CrapScoring`, `Reports`,
  `MethodScore`). Everything under `internal` is implementation.
- **The subject is reached through its public interface.** A test names only the module's public package,
  with two exceptions: it may construct the implementations from `internal` to build the module under
  test, and it may replace a port with an in-memory fake.

    ```java
    final Reports reports = new FileReports(html, json, xml);   // constructing is wiring
    reports.write(result, files);                               // every call goes through the contract
    ```

- **Public records, enums and value types are free to use** -- they are the values the contract speaks
  in (`MethodId`, `CoverageKind`, `ReportFiles`).
- **A class in `internal` with no public interface** (`Complexity`, `ExecCoverage`) is tested through the
  module interface that uses it (`CrapScoring`), with fixture classes -- not by naming it.

## Behaviour, not implementation

- **Assert outcomes**: the returned value, the file written, the exit code. Never assert which
  collaborator method was called, how often or in which order -- no `verify(...)`,
  `verifyNoInteractions`, `inOrder`, `ArgumentCaptor`.
- **A fake may count what a port answered** when the behaviour under test is a cost (files opened,
  classes parsed). Asserting that count is an outcome of the fake, not an interaction check.
- **No reflection** into the subject -- no `setAccessible`, no `Class.getDeclared*`.
- **No visibility widened for a test.** A package-private or protected member that only tests use is
  an implementation detail exposed for the test; test the behaviour through the contract instead and
  keep the member private.

## Inputs are real, small fixtures

- The inputs of fast-crap are `.class` files and `jacoco.exec` files. Prefer **real fixtures**:
  compile a tiny source with `javax.tools.ToolProvider.getSystemJavaCompiler()` into a `@TempDir`, or
  commit a small `.class`/`.exec` pair under `src/test/resources`. A hand-built byte array that only
  looks like a class file proves nothing about ASM.
- A fixture method has a known complexity and a known coverage, named in the test:
  `branchyMethodWithComplexityFive`, not `method1`.
- Write the expected CRAP value out by hand from the formula
  (`complexity^2 * (1 - coverage)^3 + complexity`) in the test, never by calling the code under test.

## Infrastructure is an in-memory fake

- **Never mock a type of this project.** A port the module depends on (an interface the domain owns,
  such as `ReportFile`) gets a hand-written in-memory fake, named `InMemory<Port>`, in the test
  package. Collaborators inside the module are wired real.
- A fake behaves like the real port for what the tests need: it stores, finds, and refuses like the
  real one would.
- **A fake never orders what it answers.** It answers in the order rows were held or asked for: a
  `List`, or a `LinkedHashMap` when it looks rows up by key, never `HashMap`/`HashSet` iteration and
  never `sorted(..)`. Why: when the subject is meant to sort (worst CRAP first), a fake that already
  sorts keeps the test green after the subject's sort is deleted. Hold rows deliberately out of the
  expected order, so the mutant that drops the sort turns the test RED.
- Write a fake when the first test needs it, and only the methods some test calls.
- **External library types may be mocked** (a Maven `Log`, `MavenProject`) -- they are not ours to
  fake. Their interactions are still not asserted.

## The white-box exemption

- Some implementations need very specific tests to be trusted -- a complex algorithm such as the
  cyclomatic-complexity walk over a method's control-flow graph. Such a test class carries
  `@WhiteBox("<reason>")` (a project-local marker annotation in the test sources) and may then reach
  the class directly, past the contract.
- **Only the user grants it.** Add `@WhiteBox` only where the user explicitly said this test is
  exempt; never add it to make a rule pass. The reason names what makes the implementation need it.
- The exemption covers reaching past the contract only. Mocking our own types, interaction checks and
  reflection stay forbidden.

## Not every class needs a unit test

- **The Maven plugin's Mojo** (in `maven.internal`) is thin glue: parameters in, library call, report out. It is tested
  through a plugin integration test (`maven-invoker-plugin` on a sample project) that runs the goal.
- **The CLI `main`** is tested by calling `CommandRun.run(args, out, err)` (in `cli.internal`, which returns
  the exit code), never by `System.exit`.
- When a class has no unit test, its behaviour is still asserted somewhere: name the test that
  covers it before deleting or skipping a unit test.
