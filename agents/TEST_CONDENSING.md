# Writing Tests Condensed

- How to add a test without adding a copy. The rules for *what* a test asserts stay in
  [`UNIT_TEST.md`](UNIT_TEST.md). This file covers *how much code* the test costs.
- The aim is the same number of tests and assertions in fewer lines, written so a reader still
  follows them. A fold that makes a test harder to read than the copies it replaced is a bad fold.

## Before you add a test

1. **Is the behaviour already asserted?** Search the tests of the module first
   ([One home per behaviour](#one-home-per-behaviour)).
2. **Is there a table it fits?** Add a row instead of a method
   ([Rows, not methods](#rows-not-methods)).
3. **Is the object wide?** Compare it to an expected file instead of writing one `assertThat` per
   field ([Expected files for wide objects](#expected-files-for-wide-objects)).
4. **Does it need a new helper?** Only if the helper passes the
   [admission rule](#helpers-the-admission-rule).
5. **Measure** the change against the [line budget](#the-line-budget).

## One home per behaviour

- **Happy paths live in one place per use case**: the unit test of the module that implements it.
  The plugin integration test and the CLI test keep what the unit tests do not assert: refusals,
  bad input, missing files, exit codes, and the wiring itself.
- A focused integration test that repeats the happy path and then adds one assertion should keep
  only that assertion.
- **A test goes only when every one of its assertions is made somewhere else, at the same strength
  or stronger.** A test that shares a name with another may still assert something the other does
  not, so a name match alone never means delete.

## Rows, not methods

- **Fold sibling tests that differ only in data or in one precondition.** Each old test becomes one
  row, and the row's label is the sentence that used to be the method name, so the report still
  reads as a list of behaviours:

  ```java
  @ParameterizedTest(name = "{0}")
  @MethodSource
  void crap_value_of(String label, int complexity, double coverage, double expected) {
      assertThat(Crap.of(complexity, coverage), closeTo(expected, 1e-9));
  }

  static Stream<Arguments> crap_value_of() {
      return Stream.of(
              arguments("untested method: complexity squared plus complexity", 5, 0.0, 30.0),
              arguments("fully covered method: only the complexity remains", 5, 1.0, 5.0),
              arguments("half covered method", 4, 0.5, 6.0));
  }
  ```

- **Label every row:** `@ParameterizedTest(name = "{0}")`, with a sentence as the first argument.
  JUnit's default label tells a reader in a failure report nothing.
- **When the rows expect different outcomes, pass the check as a named argument** (`rejectedAs(
  "negative coverage")`, `parsedAs(5)`). The check's name says what the row expects, and there is no
  `if` in the test body.
- **Stop folding when:**
  - rows need different arrange steps, not just different data;
  - the test body grows a `switch`, an `if` or a `?:` per row;
  - the rows' assertions do not overlap. Such tests are different behaviours in one method, not one
    behaviour with different data.
  Two readable tests beat one table that needs a comment per row.
- **Rows carry inputs and expected outputs, nothing else.** Group them as records where it helps. No
  boolean row parameter that switches behaviour (a boolean compared only as an expected output
  stays) and no `null` row cell. An absent input is `Optional.empty()`, an empty collection or a
  named variant. A row that would skip a step or a check is its own test.
- **No cross product in an integration test.** A row factory that runs every variant of one set
  through every variant of another costs one build per combination and pins nothing new. Run each
  variant once on one path, give every other path one row, and push the remaining variants into the
  unit test of the classifier.

## Expected files for wide objects

- **Around five field assertions on one object is the point where an expected file is shorter and
  says more.** Compare the rendered object (the text report, the HTML, the JSON) with a file under
  `src/test/resources`.
- **Strict by default.** Use a lenient comparison only when the actual output carries generated
  fields that the file does not list.
- **Leave out what cannot be static, and assert it in code.** A timestamp or an absolute path is
  asserted separately, never templated into the expected file.
- **You write the expected file yourself**, from the old assertions or from the formula, then run
  the test once to confirm it passes. A test helper that creates a missing expected file turns every
  regression into a new baseline.

## Helpers: the admission rule

A test helper earns its place when it:

- **has two or three callers or more.** A helper with a single caller is a detour; when that caller
  is in the helper's own class, the fix is `private`, not inlining.
- **has a name that says what it sets up,** for example `aClassWithComplexity(5)`,
  `coverageOf(0.5)` or `anExecFileCoveringHalf()`. Avoid names like `setup2()` or `doIt(spec, true)`.
- **keeps assertions visible.** It may arrange and act. The test body still shows what is asserted,
  or the helper's name says so. A helper named like an arrange step must not assert something the
  reader cannot see.

Helpers must not be:

- **an interface with only one real implementation.** One implementation needs no interface. A unit
  test's in-memory fake of a production port is not such a helper -- it is the port's second
  implementation ([`UNIT_TEST.md`](UNIT_TEST.md#infrastructure-is-an-in-memory-fake)).
- **a wrapper that does nothing.** A test-support method whose body is empty or only logs.
- **a helper with no callers.** When your change removes a helper's last caller, delete the helper
  in the same change.

## Readability limits

- **No generic test DSLs.** A test reads as given / when / then with named steps. It should not read
  like a small language (`scenario().with(X).expect(Y).run()`) that the reader has to learn first.
- **At most one level of indirection from test to arrange.** A test may call a helper that calls the
  fixture builder. If a helper calls a helper that calls a helper, inline one of them.
- **Complexity limits mean stop.** If a fold pushes a test class or a helper past PMD's
  cyclomatic-complexity or coupling limit, the fold is gathering too much in one place. Split by
  subject instead of suppressing the warning.
- **Class count is a cost, and so is a class that tests several subjects.** Fold classes about one
  subject into one class. Keep classes about different subjects apart.

## Folds that change a test need the user

- A **plain fold** keeps exactly the assertions of the tests it replaces: every row asserts what its
  old test asserted. Adding a row to an existing table is always allowed.
- A **union fold** means some rows gain assertions another row had. That changes what those tests
  pin, so it is the user's call. Ask first and say which rows gain which assertions.
- Never fold by removing an assertion. If it cannot be kept, leave the test as it is.

## Coverage must not drop

A condensing change keeps every covered line covered. fast-crap measures coverage with JaCoCo, so
check it with the tool's own report:

1. Before the change, run `mvn verify` and copy `target/site/jacoco/jacoco.xml` of the module.
2. After the change, run `mvn verify` again.
3. Compare the two reports line by line. Every `<line>` with `ci > 0` in the old report must still
   have `ci > 0` in the new one. Comparing totals is not enough: a lost line can hide behind a line
   gained somewhere else.
4. If a line lost coverage, find the removed or changed test that ran it, and put its assertion back
   in a row or an expected file.

## The line budget

Guidance, not a gate. Measure with `git diff --shortstat origin/main...HEAD`, split into
`src/main/java` and `src/test/java` paths.

- **Target for new work: at most about 2 net test lines per net production line.** That keeps the
  suite from growing faster than the code.
- **Over 3 to 1: work through [Before you add a test](#before-you-add-a-test) again before you
  commit.** The excess usually comes from copies, not extra behaviour: a happy path repeated in a
  focused integration test, and near-identical siblings that were never folded.
- **A ratio is not a reason to drop an assertion.** Test-only changes, refactors and bug fixes with
  a small production diff legitimately go above it.

## What stays a review question

- **A `@ParameterizedTest` without a `name`.** `@EnumSource` and `@ValueSource` tables already label
  rows by the constant or the value; everything else gets a sentence.
- **Five or more `assertThat`s on one object suggest an expected file.** Counting assertions cannot
  see whether they check one object or five.
