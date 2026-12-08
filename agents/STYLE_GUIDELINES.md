# Style guidelines

- This file is the full picture: the BAML style guidelines
  ([source](https://github.com/BoundaryML/baml/blob/canary/skills/baml-core/SKILL.md#style-guidelines))
  carried over to Java, one section per guideline, numbered as in the source.
- Java skips 2, 5 and 25: Java has no truthiness, `return` is mandatory, and error results are out of
  scope there.
- Guidelines 14, 16, 19 and 21 are judgement calls; their sections say why.
- Each section gives the rule and a short reason. Apply them while writing; when a static-analysis rule
  (PMD, Checkstyle) names one, its message carries the fix.

## 1. Name repeated values

- A literal written twice drifts apart; name it once as a constant.
- Magic numbers get a name too; -1, 0, 1, 2 and constant definitions are exempt.

## 3. Prefer a functional style, especially on containers

- Transform collections with `filter`/`map` (Java streams) instead of a loop mutating an accumulator.

## 4. Use a switch instead of if chains

- A `switch` over one value shows every case at once. The rule in
  [`CODE_STYLE.md`](CODE_STYLE.md#coding-conventions) applies: a case per known value, no `else` folding.

## 6. Use formatted strings instead of +

- `"...%s".formatted(x)` or a text block, not a literal joined with a non-literal by `+`;
  compile-time constants and annotation values are fine.

## 7. Prefer the standard library to handwritten code

- `startsWith`, `contains` and friends are tested and known; a hand-rolled check (`indexOf(y) == 0`,
  `!= -1`, `substring(0, y.length()).equals(y)`) has to be read to be trusted.

## 8. Say what a regex matches

- A regex lives in a named `static final` constant with a one-line comment above giving an example
  match. This comment is the named exception to "methods over comments"
  ([`CODE_STYLE.md`](CODE_STYLE.md#coding-conventions)).

## 9. Use a class instead of a joined string

- Two values glued with a separator (`a + ":" + b`) are a record/class with two fields.
- For fast-crap: a method is a `MethodId(className, name, descriptor)` record, never
  `className + "#" + name`.

## 10. Use a closed type for fixed sets of values

- A `String` status accepts typos; use an enum. `"html".equals(format)` on a field is the smell.

## 11. Put raw values on the enum, not in a switch

- A switch that only maps enum constants to strings is a field on the enum.

## 12. Throw error classes with data, not strings

- Throw a dedicated exception type carrying the failing data in fields, not a JDK exception with an
  interpolated message.

## 13. Use time methods instead of raw milliseconds

- `Duration.between(start, Instant.now()).toMillis()`, not `System.currentTimeMillis()` arithmetic.

## 14. Validate in a constructor

- Whether a range check belongs to a value type depends on how often the value travels. When a value
  is built in more than one place, put the check in its constructor (a `Coverage` ratio in 0..1).

## 15. Throw instead of returning sentinel values

- `-1`, `""`, `null` meaning "failed" look like real values; let the error propagate. A `catch` block
  whose last statement returns `-1`, `0`, `""`, `null` or `false` is the smell.

## 16. Catch where you can recover

- Whether one failed item should fail the batch is a domain decision. For a metrics tool: an
  unreadable `.class` file is reported, never silently skipped.

## 17. Put functions in classes

- Static methods sharing the same leading parameters are a missing class.

## 18. Implement builtin interfaces instead of ad-hoc methods

- `toString`, `Comparable`, `equals`: a `label()` or `describe()` on a type without `toString`, or an
  `isBefore(other)` without `Comparable`, is an ad-hoc version of one.

## 19. Pin the errors of your public API

- Java already pins checked exceptions in the signature; declare the ones a caller can act on.

## 20. Model states as a union, not optional fields

- Optional `result`/`error` fields allow nonsense combinations; one type per state (a sealed
  interface with one record per state).

## 21. Use one generic function instead of copies that differ by output type

- Copies that differ only by type are semantic duplicates, which token-based copy-paste detection
  misses; look for them by hand.

## 22. Put per-type behavior in an interface, not a switch

- A switch over type patterns of your own classes is a method on their common interface.

## 23. Exit early instead of nesting

- Handle the failing case first and return or throw; the rest stays flat. An `if` whose `else` is a
  single `throw` or `return` is the smell.

## 24. Catch the errors you can handle, not everything

- Name the exception types you recover from; let the rest propagate. No `catch (Exception e)`.

## 26. Write multi-line strings as text blocks

- A string literal with two or more `\n` escapes is a text block; never concatenate lines.

## 27. Throw on invalid input instead of substituting a default

- A placeholder like `"untitled"` hides the bug; throw `IllegalArgumentException`.
  `Objects.requireNonNullElse(param, literal)` and an `if` on a parameter that returns a literal are
  the smell.
