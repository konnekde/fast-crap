# Code style

- This file is the full picture: formatter/static-analysis config and coding conventions with
  examples.

## Formatting & static analysis

- **Checkstyle** (raw source text) owns layout, formatting, comments, text bans, naming deny-lists; no
  auto-formatter. Config: `checkstyle.xml`.
- **SpotBugs** (bytecode + dataflow) detects real bugs (null pointers, resource leaks); config:
  `spotbugs-exclude.xml`.
- **PMD** (typed AST) detects code shapes and smells; config: `pmd-ruleset.xml`.
- **Dead code** is PMD's: the `Unused*` family arrives with the `bestpractices` include
  (`UnusedPrivateMethod`, `UnusedPrivateField`, `UnusedLocalVariable`, `UnusedFormalParameter`,
  `UnusedAssignment`). Unused imports stay Checkstyle's.
- All three run in `mvn verify` and fail the build; GitHub Actions runs the same command. Fast local:
  `mvn checkstyle:check pmd:check spotbugs:check`.
- Import order: project packages, others, `java`, `javax`, static (blank line between groups).
- Wildcard imports always (collapse any 2+ from the same package).
- **ASCII only in source code**: never non-ASCII characters (em dashes, arrows, etc.) in `.java`
  files; use `\uXXXX` escapes in a string that needs one.
- **A coupling or complexity limit is not a reason to extract a class.** When a limit fires (PMD's
  `CouplingBetweenObjects`, a cyclomatic-complexity report level), ask which collaborator can go
  before asking which half to move. A split that only moves the count leaves one behaviour in two
  files and settles nothing. For a tool that measures the CRAP metric this matters twice: moving
  code does not lower complexity, only removing branches does.

## Coding conventions

- **Every change needs tests**: every code change MUST include corresponding tests; never implement a
  feature or fix without adding tests.
- **Contextual mimicry**: match existing code style, patterns, and libraries.
- **Minimal implementation**: only what is needed to pass the test.
- **No speculative features**: do not add functionality beyond requirements.
- **Logging**: always `org.slf4j.LoggerFactory` / `org.slf4j.Logger`. Never `System.out.println` /
  `System.err.println` in library code, not even temporarily in a test -- reach for `LOG.info(...)`
  / `LOG.debug(...)` and remove debug logging before committing. The command-line entry point is the
  one place that writes the report to standard output, through one named writer.
- **No `@SuppressWarnings`, no `NOPMD`**: never `@SuppressWarnings` or `// NOPMD`. Fix the cause
  structurally (extract a focused helper, type the value) instead of suppressing the warning.
- **A detector hit is fixed in the code, not in the detector.** Recommend rewriting the code; offer
  narrowing the detector only as a later option, and only when the hit is outside the rule's stated
  intent.
- **A new detector ships as a warning.** Its existing hits are not fixed on the branch that adds it;
  the hit count decides per rule when it becomes an error.
- **A string written twice in main code is a constant**: name it once on the type that owns it. The
  empty string and a single character are not counted.
- **No `Co-Authored-By`**: never add a `Co-Authored-By` line to commit messages.
- **Methods over comments**: never comment what code does.
  - Treat every comment you are about to write as a smell -- evidence the method's intent reads
    badly. Fix: a better name or a new well-named method, not a comment.
  - Extract intent-revealing methods with descriptive names (`returnEarlyIfNothingCovered()`, not
    `// Skip methods without any probe hit`).
  - Applies to test code too: a comment narrating test steps means a named helper should carry that
    intent.
  - One exception: a regex constant carries a one-line comment giving an example match
    ([`STYLE_GUIDELINES.md`](STYLE_GUIDELINES.md#8-say-what-a-regex-matches)).
  - Default to zero comments; the rare survivor explains *why* (a non-obvious constraint or
    rationale), never *what* -- capped at **four sentences**, in every comment type (block,
    Javadoc, YAML, inline).
  - A comment is re-read on every visit; a paragraph of incident history is a recurring tax -- that
    narrative belongs in the commit message, read once and on purpose.
  - State the rule and the consequence, then stop.
- **Names transmit intent, then are as short as possible**: every variable and method name transmits
  intent -- never opaque shorthand (`real`, `tmp`, `r`, `data2`, `list1`).
  - Keep names as short as possible while still conveying the role, **especially local variables**:
    shortest term that names the thing (`worst` / `uncovered`, not `r`, not
    `theMethodWithTheHighestCrapValueFound`).
  - Intent is non-negotiable; brevity is the tiebreaker.
- **Switch over if/else and ternary for discriminator mapping**: mapping a value to one of several
  enum/constant outcomes uses an explicit `switch` case per known value -- including the "obvious" one.
  - Never fold one outcome into an `else` or a ternary (`x.equals(A) ? A : B`), never let `default`
    stand in for a real case. Keep `default` only for genuinely unknown input.
  - Example: mapping a report format name switches `case "text"` / `case "html"` explicitly rather
    than treating "not html" as text.
  - Makes the full set of handled values visible at a glance; fails loudly to extend when a new
    value is added.
- **No `default` methods in interfaces (by default)**: shared logic across several implementations
  goes into a collaborator they call, never onto the interface; prefer one cohesive method over a
  wide interface plus a `default` that stitches it together. Test sources are exempt.
- **Validation placement: input-shape rules at the boundary; invariants in the domain class
  constructor.**
  - **Input-shape** rules -- which flag values the command line accepts, which Maven parameters are
    required -- go in the **entry point** (CLI or Mojo).
  - **Domain** rules -- invariants intrinsic to a value regardless of how it was built (a coverage
    ratio lies in 0..1, a complexity is at least 1) -- go in the **domain class itself**.
  - A domain class enforces its invariants in its constructor (throwing on violation); the entry
    point translates that failure into the exit code and message.
- **Test failures need root cause analysis**: a timeout failure is never fixed by raising the timeout.
  - Investigate the real root cause (wrong data, missing setup, a stale `.class` fixture).
  - The timeout is almost never the actual problem.
- **Name the domain concept -- primitives are not minimal**: when a domain concept travels as a
  `String`/`double`/`Map`, or a rule sequence repeats as procedure inside an entry-point class,
  extract the named domain type even with a single reader.
  - Example: a `MethodId` (class, name, descriptor) instead of a joined string key; a `Coverage`
    ratio instead of a bare `double`.
  - The minimalism ladder's "does this need to exist?" applies to speculative *features*, not to
    naming concepts the code already manipulates.
- **Mechanics come from the platform; concepts get types**: for parsing, encoding, splitting and
  escaping (paths, XML, descriptors), the platform's parser/builder is the authority.
  - Never hand-roll a path joiner or a regex splitter that `java.nio.file.Path` or the JDK already
    provides. For bytecode, ASM's `Type` parses descriptors; do not split `(Ljava/lang/String;)V`
    by hand.
- **Clean path or nothing**: when a design hinges on a library behavior (an ASM visitor order, how
  JaCoCo orders its probe array, an SPI being honored), spike that behavior first as a go/no-go gate.
  - If the spike shows the clean path is blocked, ship nothing and defer the feature -- never a
    wrapper or workaround coupling the code to library internals.
  - Sibling rule: never add fault tolerance (null filters, catch-and-continue, silent fallbacks) to
    mask a stricter contract breaking callers -- surface the breakage.
  - The strictness is the design; failing call sites signal something upstream is wrong -- report
    them as "X breaks because Y now refuses to do Z" and point at the call site, not the new code.
  - If it is unclear whether the strict behaviour was deliberate, ask before adding tolerance.
- **Pass null through, do not branch on it at every call site**: when a value is legitimately
  nullable, do not wrap every conversion in a `value != null ? convert(value) : null` ternary at the
  caller.
  - Make the converter null-robust at its definition (return `null` when given `null`) and pass the
    value straight through.
  - Null guards belong at one place (the converter or the boundary that decides what null means),
    not at every call site.
- **Collaborators arrive through the constructor**: a class declares its collaborators as final
  fields, taking them as parameters of one constructor that assigns them. No static singletons, no
  service locators, no setters for required collaborators.
  - One honest way to build the class; a reader sees everything it depends on in a single signature.

The shape:

```java
final class FileReports implements Reports {

    private final ReportFile html;

    private final ReportFile json;

    FileReports(ReportFile html, ReportFile json) {
        this.html = html;
        this.json = json;
    }
}
```

- **A method named `of` or `from` builds the type it is declared on.** One that answers anything
  else has borrowed a name that reveals nothing. Name it for what it answers.
- **No method is named `in` or `refusal`.** `in` says where the method is used, `refusal` what kind
  of thing it answers, and neither says what comes back: name the answer (`methodsIn(classFile)`,
  `thresholdExceededMessage`).
- **A method whose whole body forwards its own arguments to a sibling is a second name for one
  thing.** Call the sibling directly, or move the rule out.
  - Exempt, being required rather than redundant: an `@Override` an interface obliges, a `protected`
    method existing for a subclass to override, and a call on a constant field that delegates to a
    collaborator.

## Development loop

- A test lands green together with the code that makes it green; a red test is left behind only when
  the user asked for the test alone.

When tests are already failing:
- Run all tests (or the tests you were told to run) and pick one failure.
- Read the test's intention.
- Change the production code until it is green. Changing the test itself changes the intent it
  pins -- the user's call.
- If you hit a roadblock, stop and explain what is stopping you.

## Reversing an earlier decision

- When the user reverses a decision -- even one you made exactly as originally asked -- undo it
  **fully, in the same change**: code, unit tests, and the docs that describe it.
- A revert that leaves a test or a doc still asserting the superseded behaviour is a half-revert --
  the next session reads the leftovers as the current intent.
- Do not re-defend the superseded choice while undoing it. The user has already weighed it;
  restating the case for it turns a mechanical revert into a negotiation.
- Log the exchange in the dissent log (see [`PROCESS.md`](PROCESS.md#dissent-log)) and move on.
