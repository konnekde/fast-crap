package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TypeScriptScoringTest {

    private static final Map<String, Integer> NOT_PARSED = Map.of(" (not parsed)", 0);

    private static final String ONE = IstanbulProject.THIN_TYPESCRIPT_SOURCE;

    private static final String TWO = "function two(): number { return 2; }\n";

    private static final List<IstanbulProject.Hit> THIN_COVERAGE = IstanbulProject.THIN_TYPESCRIPT_COVERAGE;

    private static String ts(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    private static Map<String, Integer> complexities(Path dir, String file, String source) throws Exception {
        final String shown = dir.resolve(file).toString();
        return IstanbulProject.at(dir).file(file, source).istanbul().score(30.0).scores().stream()
                .collect(Collectors.toMap(score -> score.id().displayName().substring(shown.length()),
                        MethodScore::complexity));
    }

    @Test
    void one_function_is_read(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/one.ts", ONE).istanbul(THIN_COVERAGE)
                .score(30.0);

        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    @Test
    void two_functions_are_parsed(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir)
                .file("src/one.ts", ONE).istanbul(THIN_COVERAGE)
                .file("src/two.ts", TWO).istanbul(THIN_COVERAGE);

        assertEquals(Map.of(dir.resolve("src/one.ts") + "#one", 1, dir.resolve("src/two.ts") + "#two", 1),
                project.score(30.0).scores().stream()
                        .collect(Collectors.toMap(score -> score.id().displayName(), MethodScore::complexity)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("extensions")
    void mts_and_cts_files_are_read_like_ts_files(String label, String file, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, file, source));
    }

    static Stream<Arguments> extensions() {
        return Stream.of(
                Arguments.of("an ES module", "src/a.mts", ts(
                        "import { a } from './a.mjs';",
                        "export function f(): void {}"),
                        Map.of("#f", 1)),
                Arguments.of("a CommonJS module", "src/a.cts", ts(
                        "const a = require('./a.cjs');",
                        "module.exports = function (): number { return a; };"),
                        Map.of("#$function@2", 1)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"d.ts", "d.mts", "d.cts"})
    void a_declaration_file_gives_no_rows_and_is_never_parsed(String extension, @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/one.ts", ONE).istanbul(THIN_COVERAGE)
                .file("src/types." + extension, ts(
                        "declare function f(): void;",
                        "declare class X { m(): void; }",
                        "export interface I { x(): void; }")).istanbul(IstanbulProject.stmt(1, 0, 1))
                .file("src/broken." + extension, ts("declare const x: ;")).istanbul(IstanbulProject.stmt(1, 0, 1))
                .score(30.0);

        assertEquals(List.of(dir.resolve("src/one.ts") + "#one"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of(), result.warnings());
    }

    private static void assertNothingToScore(Path dir, IstanbulProject project) throws Exception {
        final Path report = project.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: no functions to score in " + report, refusal.getMessage());
        assertEquals(List.of(), refusal.warnings());
    }

    @Test
    void a_report_naming_only_a_declaration_file_has_nothing_to_score(@TempDir Path dir) throws Exception {
        assertNothingToScore(dir, IstanbulProject.at(dir).file("src/types.d.ts", ts("declare function f(): void;"))
                .istanbul(IstanbulProject.stmt(1, 0, 1)));
    }

    private static final String TYPES_ONLY = ts(
            "export interface Priced { price: number }",
            "export type Id = string;");

    @Test
    void a_file_of_types_only_gives_no_rows(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/one.ts", ONE).istanbul(THIN_COVERAGE)
                .file("src/types.ts", TYPES_ONLY).istanbul(IstanbulProject.stmt(1, 0, 1), IstanbulProject.stmt(2, 0, 1))
                .score(30.0);

        assertEquals(List.of(dir.resolve("src/one.ts") + "#one"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void a_report_naming_only_a_file_of_types_has_nothing_to_score(@TempDir Path dir) throws Exception {
        assertNothingToScore(dir, IstanbulProject.at(dir).file("src/types.ts", TYPES_ONLY)
                .istanbul(IstanbulProject.stmt(1, 0, 1), IstanbulProject.stmt(2, 0, 1)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("syntax")
    void typescript_syntax_parses(String label, String source, Map<String, Integer> expected, @TempDir Path dir)
            throws Exception {
        assertEquals(expected, complexities(dir, "src/a.ts", source));
    }

    private static final String OBJECT_TYPES = ts(
            "interface Priced { price(): number; total?: number; readonly id: string; onClick: () => void; }",
            "interface A extends B, C<T> { a: string, b: number",
            "    c: boolean }",
            "interface M {",
            "    m?(): void;",
            "    [k: string]: T;",
            "    readonly [j: number]: T;",
            "    (x: number): string;",
            "    new (x: number): M;",
            "    get x(): number;",
            "    set x(v: number);",
            "    [Symbol.iterator](): Iterator<T>;",
            "    [concat]: <S extends readonly X[]>(s: S) => R;",
            "}",
            "type Fn = (x: number) => string;",
            "type Obj = { f(): void };",
            "function f() {}");

    private static final String STRICT = "'use strict';\n";

    private static final String CLASSES = ts(
            "@Component({ selector: 'x' })",
            "export abstract class Cart<T> extends Base<T> implements A, B {",
            "    private readonly a: number = 1;",
            "    public static b = 2;",
            "    protected abstract c: string;",
            "    declare d: number;",
            "    override e = 3;",
            "    accessor f = 4;",
            "    #g: number;",
            "    private root!: string",
            "    startupTime = 0",
            "    h?: string;",
            "    [key: string]: unknown;",
            "    static readonly i: number;",
            "    constructor(x: number);",
            "    constructor(x: string)",
            "    constructor(public readonly items: Item[], private tax = 0, @Inject(X) y?: number) { super(); }",
            "    private static async load(): Promise<void> {}",
            "    abstract area(): number;",
            "    protected abstract name(): string;",
            "    m?(): void;",
            "    #p(): number { return 1; }",
            "    @log() total(): number { return 1; }",
            "    @dec() get v(): number { return 1; }",
            "    @dec() accessor w = 1;",
            "    @Input() prop: string;",
            "    set s(@Inject(X) x: number) {}",
            "}");

    static Stream<Arguments> syntax() {
        return Stream.of(
                Arguments.of("annotations", ts(
                        "const o = { m<T>(x: T): T { return x; } };",
                        "function controllable<T>(): {",
                        "    value: T;",
                        "};",
                        "function f(this: Window, { a }: P, b?: string, ...xs: number[]): "
                                + "{ name: string; color?: C }[] {",
                        "    let c: T = a;",
                        "    h(function <T>(x: T): T { return x; });",
                        "    return [];",
                        "}"),
                        Map.of("#m", 1, "#f", 1, "#f$function@7", 1)),
                Arguments.of("type parameters", ts(
                        "export function a<D extends Date = Date>(x: D): D { return x; }",
                        "export function b<",
                        "    A extends string,",
                        "    B = A,",
                        ">(x: A): B { return x; }",
                        "function d<const T>(x: T): T { return x; }",
                        "const e = <T,>(x: T) => x;",
                        "const g = <T>(x: T) => x;",
                        "class Box<in out T> { open() { return 1; } }",
                        "interface Pair<K, V> { key: K }"),
                        Map.of("#a", 1, "#b", 1, "#d", 1, "#e", 1, "#g", 1, "#Box.open", 1)),
                Arguments.of("type expressions", ts(
                        "type A = | 'a' | 'b';",
                        "type B = keyof T & typeof x;",
                        "type C = T[K] | T[] | readonly T[] | (A | B)[];",
                        "type D = (() => void) | undefined;",
                        "type E = [('a' | 'b')?];",
                        "type F = (x: T) => U;",
                        "type G = new () => T;",
                        "type H = abstract new () => T;",
                        "type I = 1 | -1 | 'x' | true | null | 10n;",
                        "type J = typeof import('./x');",
                        "type K = import('./x').T;",
                        "type L = unique symbol;",
                        "type M = Map<string, Array<Set<number>>>;",
                        "function f(): Promise<Array<number>> {",
                        "    const m = new Map<string, Set<T>>();",
                        "    return g<A<B>>(m);",
                        "}"),
                        Map.of("#f", 1)),
                Arguments.of("shifts still parse", ts(
                        "function f(a, b, x) {",
                        "    const m: Array<Array<number>> = [];",
                        "    a >> 1; a >>> 2; a >>= 1; a >= b; x = a > b;",
                        "    return m;",
                        "}"),
                        Map.of("#f", 1)),
                Arguments.of("tuples", ts(
                        "type A = [a: string, b?: number];",
                        "type B = [string, number?];",
                        "type C = [...T[]];",
                        "type D = [first: string, ...rest: number[]];",
                        "type E = [];",
                        "type F = readonly [string];",
                        "function f() {}"),
                        Map.of("#f", 1)),
                Arguments.of("conditional types", ts(
                        "type A<T, U, X, Y> = T extends U ? X : Y;",
                        "type B<T> = T extends string ? 'a' : T extends number ? 'b' : never;",
                        "type C<T> = T extends Array<infer U> ? U : never;",
                        "type D<T> = T extends [infer S extends string, ...infer R] ? S : never;",
                        "type E = typeof x extends Set<infer T> ? T : never;",
                        "type F<K> = [K] extends [never] ? A : B;",
                        "function f(): T extends U ? A : B { return a; }",
                        "function g() { type L<T> = T extends U ? X : Y; }"),
                        Map.of("#f", 1, "#g", 1)),
                Arguments.of("mapped and template literal types", ts(
                        "type A<T> = { [K in keyof T]?: T[K] };",
                        "type B<T> = { -readonly [K in keyof T]-?: T[K] };",
                        "type C<T> = { +readonly [K in keyof T]+?: T[K] };",
                        "type D<T> = { [K in keyof T as Exclude<K, 'x'>]: T[K] };",
                        "type E = `on${Capitalize<string>}`;",
                        "function f() {}"),
                        Map.of("#f", 1)),
                Arguments.of("object types and interfaces", OBJECT_TYPES,
                        Map.of("#f", 1)),
                Arguments.of("type predicates", ts(
                        "function a(x: unknown): x is Cart { return true; }",
                        "function b(x: unknown): asserts x is Cart {}",
                        "function c(x: unknown): asserts x {}",
                        "function d(this: Cart): this is Cart { return true; }",
                        "type G = (x: unknown) => x is Cart;"),
                        Map.of("#a", 1, "#b", 1, "#c", 1, "#d", 1)),
                Arguments.of("expressions", ts(
                        "function f(v, x, y, a, b, c, g) {",
                        "    v as Cart;",
                        "    (x as { k?: T }).k;",
                        "    [1, 2] as const;",
                        "    v satisfies P;",
                        "    (v satisfies P);",
                        "    g(v satisfies P);",
                        "    <number>y;",
                        "    a!.b;",
                        "    c!;",
                        "    f<number>(x);",
                        "    new Map<string, T>();",
                        "    h(async <T>(x: T) => x);",
                        "    a ??= b; a ||= b; a &&= b;",
                        "}"),
                        Map.of("#f", 4, "#f$arrow@13", 1)),
                Arguments.of("contextual keywords stay names", ts(
                        "function f(type: string, number: number) {",
                        "    let declare, namespace, module, abstract, readonly, keyof, infer, is, asserts;",
                        "    let satisfies, override, accessor, global, unique, out, any, never, unknown;",
                        "    const o = { type: 'x', as: 1, of: 2 };",
                        "    o.type; node.type; module.ResolveFnOutput;",
                        "    type = next();",
                        "}",
                        "interface I { type?: string }",
                        "class X { type() {} get type() {} async() {} declare() {} }",
                        "const declare = () => 1;"),
                        Map.of("#f", 1, "#declare", 1, "#X.type", 1, "#X.get type", 1, "#X.async", 1,
                                "#X.declare", 1)),
                Arguments.of("declarations", ts(
                        "let x!: T;",
                        "type A<T> = T[];",
                        "interface I { a: number }",
                        "enum Color { Red, Green = 'g' }",
                        "const enum E { A = 1 }",
                        "namespace A.B { }",
                        "module M { }",
                        "function f() {",
                        "    using r = open();",
                        "}",
                        "async function g() {",
                        "    await using r = open();",
                        "}"),
                        Map.of("#f", 1, "#g", 1)),
                Arguments.of("ambient declarations", ts(
                        "declare enum E { A }",
                        "declare module 'm' { export function g(): void; }",
                        "declare function f(): void;",
                        "declare function f2(): void",
                        "declare class X { m(): void }",
                        "declare global { interface Window { a: number } }",
                        "declare const c: number;",
                        "export declare function h(): void;",
                        "function one() {}"),
                        Map.of("#one", 1)),
                Arguments.of("modules", ts(
                        "import type { A } from './a';",
                        "import { type A, b } from './a';",
                        "export type { A };",
                        "export type * from './a';",
                        "import d from './d.json' with { type: 'json' };",
                        "export = f;",
                        "import x = require('x');",
                        "import y = A.B;",
                        "export as namespace N;",
                        "function f() {}"),
                        Map.of("#f", 1)),
                Arguments.of("classes", CLASSES,
                        Map.of("#Cart.constructor", 1, "#Cart.load", 1, "#Cart.#p", 1, "#Cart.total", 1,
                                "#Cart.get v", 1, "#Cart.set s", 1)),
                Arguments.of("an arrow body of statements without semicolons", ts(
                        "const x = () => {",
                        "    a",
                        "    b(2)",
                        "};",
                        "const satisfies = 1;",
                        "function y() { return satisfies satisfies number; }"),
                        Map.of("#x", 1, "#y", 1)),
                Arguments.of("type modifiers on export and import specifiers", ts(
                        "export { A, type B } from './b.js';",
                        "export { type C };",
                        "import { type D as E, F } from './d.js';",
                        "function f() {}"),
                        Map.of("#f", 1)),
                Arguments.of("typeof this in types", ts(
                        "class C {",
                        "    m(): void {",
                        "        let a: (typeof this)['resolve'];",
                        "        let b: (typeof this.options.limits)[];",
                        "    }",
                        "}"),
                        Map.of("#C.m", 1)),
                Arguments.of("a getter with a return type in an object literal", ts(
                        "const o = { get value(): number { return 1; }, set value(v: number) {} };"),
                        Map.of("#get value", 1, "#set value", 1)),
                Arguments.of("a catch variable with a type", ts(
                        "function f() { try { g(); } catch (err: any) { h(err); } }"),
                        Map.of("#f", 1)),
                Arguments.of("an escaped backtick in a template", ts(
                        "function f() { return `\\`${a}\\` and \\`b\\``; }"),
                        Map.of("#f", 1)),
                Arguments.of("await on a line of its own is no declaration", ts(
                        "async function f() {",
                        "    run()",
                        "    await waitForExit",
                        "    clearTimeout(timeout)",
                        "}"),
                        Map.of("#f", 1)),
                Arguments.of("an index in the condition of the only statement of an arrow body", ts(
                        "const x = (a: number[], i: number) => {",
                        "    if (a[i]) { run(); }",
                        "};",
                        "const y = (a: number[], i: number) => {",
                        "    while (a[i]) {}",
                        "};"),
                        Map.of("#x", 2, "#y", 2)),
                Arguments.of("trailing commas", ts(
                        "function f(",
                        "    a: number,",
                        "    b: string,",
                        "): void {}",
                        "const g = (a: number, b: number,) => a;",
                        "class C { m(a: number,) {} }"),
                        Map.of("#f", 1, "#g", 1, "#C.m", 1)),
                Arguments.of("classes after 'use strict'", STRICT + CLASSES,
                        Map.of("#Cart.constructor", 1, "#Cart.load", 1, "#Cart.#p", 1, "#Cart.total", 1,
                                "#Cart.get v", 1, "#Cart.set s", 1)),
                Arguments.of("interfaces after 'use strict'", STRICT + OBJECT_TYPES,
                        Map.of("#f", 1)),
                Arguments.of("JavaScript syntax the copy keeps", ts(
                        "#!/usr/bin/env node",
                        "const big = 1_000_000;",
                        "const meta = import.meta.url;",
                        "const s = \"a" + (char) 0x2028 + "b\";",
                        "export function f(): number { return big; }"),
                        Map.of("#f", 1)),
                Arguments.of("a call after an as union on the next line", ts(
                        "class C {",
                        "    static make(t: T) {",
                        "        const s = new this(t) as A | B | C",
                        "        store(s)",
                        "    }",
                        "}"),
                        Map.of("#C.make", 1)),
                Arguments.of("a call after an as type on the next line, whatever new takes", ts(
                        "function f(t: T) {",
                        "    const a = new this(t) as A",
                        "    const b = new C.Inner(t) satisfies A",
                        "    const c = new X(t) as A | B | C",
                        "    const d = g(t) as A | B | C",
                        "    store(a)",
                        "}"),
                        Map.of("#f", 1)),
                Arguments.of("a nested generic closed by >>= is not parsed", ts(
                        "function f() {",
                        "    let x: Array<Array<number>>= [];",
                        "}"),
                        Map.of(" (not parsed)", 0)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("names")
    void functions_are_named_like_function_name_in_typescript(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.ts", source));
    }

    static Stream<Arguments> names() {
        return Stream.of(
                Arguments.of("declarations, a method, a constructor and typed function values", ts(
                        "function formatPrice(p: number): string { return p.toFixed(2); }",
                        "class Cart { constructor() { this.a = 1; } total(): number { return 1; } }",
                        "const price = (p: number): string => p.toFixed(2);",
                        "const g: Fn = function () { return 1; };"),
                        Map.of("#formatPrice", 1, "#Cart.constructor", 1, "#Cart.total", 1, "#price", 1, "#g", 1)),
                Arguments.of("accessors, an object method, a class expression, a default export and a nested function",
                        ts(
                        "class Cart {",
                        "    get total(): number { return 1; }",
                        "    set total(v: number) { this.v = v; }",
                        "}",
                        "const api = { load(): number { return 1; } };",
                        "const Box = class { open(): number { return 1; } };",
                        "export default function (): number { return 1; }",
                        "function outer(): void {",
                        "    function inner(): number { return 1; }",
                        "}"),
                        Map.of("#Cart.get total", 1, "#Cart.set total", 1, "#load", 1, "#Box.open", 1,
                                "#default", 1, "#outer", 1, "#outer.inner", 1)),
                Arguments.of("modifiers stay out of the name", ts(
                        "class Cart {",
                        "    private static async load(): Promise<void> {}",
                        "    protected *ids(): Generator<number> { yield 1; }",
                        "    public static create() { return 1; }",
                        "    override total() { return 1; }",
                        "    map<T>(f: (x: Item) => T): T[] { return []; }",
                        "}"),
                        Map.of("#Cart.load", 1, "#Cart.ids", 1, "#Cart.create", 1, "#Cart.total", 1, "#Cart.map", 1)),
                Arguments.of("an arrow class field takes the field's name", ts(
                        "class Cart {",
                        "    onClick = (e: Event): void => {};",
                        "    private readonly handle = () => {};",
                        "    static make = (): Cart => new Cart();",
                        "    onKey: (e: Event) => void;",
                        "}"),
                        Map.of("#Cart.onClick", 1, "#Cart.handle", 1, "#Cart.make", 1)),
                Arguments.of("unnamed callbacks are rows of their own", ts(
                        "class Cart {",
                        "    total(items: Item[]) {",
                        "        items.map((x: Item) => x.price);",
                        "        items.map(function (x: Item) { return x; });",
                        "        items.map((x) =>",
                        "            x.map((y) => y));",
                        "    }",
                        "}",
                        "run(<T,>(x: T) => x);"),
                        Map.of("#Cart.total", 1, "#Cart.total$arrow@3", 1, "#Cart.total$function@4", 1,
                                "#Cart.total$arrow@5", 1, "#Cart.total$arrow@5$arrow@6", 1, "#$arrow@9", 1)),
                Arguments.of("two arrows on one line are told apart by column", ts(
                        "run(() => 1, () => 2);"),
                        Map.of("#$arrow@1:5", 1, "#$arrow@1:14", 1)),
                Arguments.of("slice 2 close decisions", ts(
                        "function f(cb = (): number => a ? 1 : 2) { return cb(); }",
                        "class Cart { [Symbol.iterator]() { return 1; } }",
                        "const { g = function () { return 1; } }: O = o;",
                        "const [h = () => 1] = a;"),
                        Map.of("#f", 1, "#f$arrow@1", 2, "#Cart.[Symbol.iterator]", 1, "#g", 1, "#h", 1)),
                Arguments.of("a private method and an abstract class", ts(
                        "class Cart { #x(): number { return 1; } #count = 0; }",
                        "export abstract class Shape {",
                        "    abstract area(): number;",
                        "    protected abstract name(): string;",
                        "    describe(): string { return ''; }",
                        "}"),
                        Map.of("#Cart.#x", 1, "#Shape.describe", 1)),
                Arguments.of("overloads give one row", ts(
                        "class Cart {",
                        "    add(x: number): void;",
                        "    add(x: string): void;",
                        "    add(x: number | string) { if (x) { return; } }",
                        "    constructor(a: number);",
                        "    constructor(a: string);",
                        "    constructor(a: number | string) {}",
                        "}",
                        "function parse(x: number): void;",
                        "function parse(x: string): void",
                        "function parse(x: number | string) {}"),
                        Map.of("#Cart.add", 2, "#Cart.constructor", 1, "#parse", 1)),
                Arguments.of("an object literal property holding a function takes its key, quotes dropped", ts(
                        "const o = { total: () => 1, 'a-b': () => 2, \"c\": function () { return 3; } };"),
                        Map.of("#total", 1, "#a-b", 1, "#c", 1)),
                Arguments.of("a getter and a setter of an object literal", ts(
                        "const o = { get total(): number { return 1; }, set total(v: number) { this.v = v; } };"),
                        Map.of("#get total", 1, "#set total", 1)),
                Arguments.of("a function in a decorator is a row under the class", ts(
                        "@Component(() => Item)",
                        "class Cart {",
                        "    @Type(() => Item) items: Item[];",
                        "}"),
                        Map.of("#Cart.$arrow@1", 1, "#Cart.$arrow@3", 1)),
                Arguments.of("a type operator does not hide a name", ts(
                        "const f = (() => 1) as Fn;",
                        "export const handler = (async () => {}) satisfies Handler;",
                        "const g = (() => 1)!;"),
                        Map.of("#f", 1, "#handler", 1, "#g", 1)),
                Arguments.of("a named function expression keeps its own name for what it holds", ts(
                        "const f = function g() { return () => 1; };"),
                        Map.of("#g", 1, "#g$arrow@1", 1)),
                Arguments.of("a comma expression hides a name", ts("const f = (0, () => 1);"),
                        Map.of("#$arrow@1", 1)));
    }

    @Test
    void a_namespace_is_a_container_like_a_class(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("#Shop.total", 1, "#Shop.Cart.pay", 1, "#Shop.f", 1, "#A.f", 1, "#B.f", 1, "#C.D.f", 1),
                complexities(dir, "src/a.ts", ts(
                        "namespace Shop {",
                        "    export function total() {}",
                        "    export class Cart { pay() {} }",
                        "    export const f = () => 1;",
                        "}",
                        "namespace A { function f() {} }",
                        "namespace B { function f() {} }",
                        "namespace C.D { export function f() {} }")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("complexityRules")
    void the_complexity_of_a_function_body(String label, String[] body, int expected, @TempDir Path dir)
            throws Exception {
        final String[] lines = Stream.concat(
                Stream.of("function run(a: any, b: any, c: any, xs: any[], k: string, f?: () => void): any {"),
                Stream.concat(Stream.of(body), Stream.of("}"))).toArray(String[]::new);

        assertEquals(Map.of("#run", expected), complexities(dir, "src/a.ts", ts(lines)));
    }

    private static Arguments rule(String label, int expected, String... body) {
        return Arguments.of(label, body, expected);
    }

    static Stream<Arguments> complexityRules() {
        return Stream.of(
                rule("a straight line", 1, "return 1;"),
                rule("if and else if", 3, "if (a) { return 1; } else if (b) { return 2; }", "return 3;"),
                rule("while", 2, "while (a) { a--; }"),
                rule("do while", 2, "do { a--; } while (a);"),
                rule("for with a condition", 2, "for (let i = 0; i < 3; i++) { b = i; }"),
                rule("for without a condition adds nothing", 1, "for (;;) { break; }"),
                rule("for in", 2, "for (const x in a) { b = x; }"),
                rule("for of", 2, "for (const x of a) { b = x; }"),
                rule("for await", 2, "for await (const x of xs) { b = x; }"),
                rule("&&", 2, "return a && b;"),
                rule("||", 2, "return a || b;"),
                rule("?:", 2, "return a ? 1 : 2;"),
                rule("??", 2, "return a ?? b;"),
                rule("&&=", 2, "a &&= b;", "return a;"),
                rule("||=", 2, "a ||= b;", "return a;"),
                rule("??=", 2, "a ??= b;", "return a;"),
                rule("two ?. in a chain", 3, "return a?.b?.c;"),
                rule("?.()", 2, "return f?.(a);"),
                rule("?.[]", 2, "return a?.[k];"),
                rule("bitwise operators add nothing", 1, "return a & b | c;"),
                rule("case labels sharing a body count once, a default adds nothing", 3,
                        "switch (a) { case 1: case 2: return 1; case 3: return 3; default: return 4; }"),
                rule("a switch with only a default adds nothing", 1, "switch (a) { default: return 1; }"),
                rule("a last case without a body counts", 3, "switch (a) { case 1: return 1; case 2: }"),
                rule("try, catch and finally add nothing", 1,
                        "try { return 1; } catch (e) { return 2; } finally { b = 2; }"),
                rule("a label adds nothing", 2, "outer: for (const x of xs) { break outer; }"),
                rule("operators inside strings, regular expressions, comments, template text and types add nothing",
                        1,
                        "const s = 'a && b || c?.d if (x)';",
                        "const r = /a&&b||c?.d/;",
                        "// if (a) && ||",
                        "/* a ? b : c */",
                        "const t: 'a && b' = 'a && b';",
                        "const u: `a && ${string}` = `a && b`;",
                        "return `a && b || c?.d if (x)`;"),
                rule("a template expression adds its own decisions", 2, "return `x${a ? b : c}y`;"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("typedComplexity")
    void type_syntax_adds_nothing_and_decides_nothing(String label, String source, Map<String, Integer> expected,
            @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.ts", source));
    }

    static Stream<Arguments> typedComplexity() {
        return Stream.of(
                Arguments.of("a default parameter value adds nothing", ts(
                        "function f(a: number = b ? 1 : 2): number { return a; }"),
                        Map.of("#f", 1)),
                Arguments.of("an if in an arrow callback counts for the arrow only", ts(
                        "function f(xs: number[]) {",
                        "    return xs.map((x: number) => { if (x) { return 1; } return 2; });",
                        "}"),
                        Map.of("#f", 1, "#f$arrow@2", 2)),
                Arguments.of("an arrow in a template expression is a row of its own", ts(
                        "function f() {",
                        "    return `x${(() => 1)()}`;",
                        "}"),
                        Map.of("#f", 1, "#f$arrow@2", 1)),
                Arguments.of("only ?. counts among the question marks", ts(
                        "class C {",
                        "    y?: string;",
                        "    m?(): void;",
                        "    f(x?: number): T extends U ? A : B { return a?.b; }",
                        "}",
                        "interface I { n?(): void; }"),
                        Map.of("#C.f", 2)),
                Arguments.of("a comparison is not a type argument", ts(
                        "function a() { if (a < b && c > d) {} }",
                        "function b() { return a < b ? x : y; }",
                        "function c() { return f<number>(x) ?? 0; }",
                        "function d() { if (a < (b as number)) {} }"),
                        Map.of("#a", 3, "#b", 2, "#c", 2, "#d", 2)),
                Arguments.of("a generic call or a comparison parses either way", ts(
                        "function a() { g(a < b, c > (d)); }",
                        "function b() { a < b > (c); }",
                        "function c() { f<T>",
                        "(x); }",
                        "function d() { const g = f<string>; }",
                        "function e() { return f?.<number>(x); }"),
                        Map.of("#a", 1, "#b", 1, "#c", 1, "#d", 1, "#e", 2)),
                Arguments.of("a conditional or an arrow", ts(
                        "function a() {",
                        "    return a ? (b) : c => d;",
                        "}",
                        "function b() {",
                        "    return a ? (b): T => d : e;",
                        "}",
                        "function c() {",
                        "    return a ? (x: T): T => x : id;",
                        "}"),
                        Map.of("#a", 2, "#a$arrow@2", 1, "#b", 2, "#b$arrow@5", 1, "#c", 2, "#c$arrow@8", 1)),
                Arguments.of("decorators add nothing to what they decorate", ts(
                        "@Component(() => Item)",
                        "class Cart {",
                        "    @memo(a ? 1 : 2) total() { return 1; }",
                        "    m(@Inject(X) x: number) { return 1; }",
                        "}"),
                        Map.of("#Cart.$arrow@1", 1, "#Cart.total", 1, "#Cart.m", 1)),
                Arguments.of("class fields and static blocks are not functions", ts(
                        "class Cart {",
                        "    static { if (a) {} }",
                        "    x: number = a ? 1 : 2;",
                        "    m() { return 1; }",
                        "}"),
                        Map.of("#Cart.m", 1)),
                Arguments.of("parameter properties add nothing", ts(
                        "class Cart extends Base {",
                        "    constructor(public readonly items: Item[], private tax = 0, override name: string,",
                        "            protected x?: number, public t: number = rate ?? 0) { super(); }",
                        "}"),
                        Map.of("#Cart.constructor", 1)),
                Arguments.of("enum and namespace bodies are file-level code", ts(
                        "enum E { A = a ? 1 : 2 }",
                        "namespace N { if (a) {} }",
                        "function f() { return 1; }"),
                        Map.of("#f", 1)));
    }

    private static final Map<String, Integer> PARSED = Map.of("#f", 1);

    @ParameterizedTest(name = "{0}")
    @MethodSource("regexOrDivision")
    void a_slash_is_a_division_or_a_regular_expression_by_the_token_before_it(String label, String statement,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.ts", ts(
                "function f(a: any, b: any, c: any, x: any, s: string, y: string, o: any, ok: boolean, module: any) {",
                statement,
                "}")));
    }

    static Stream<Arguments> regexOrDivision() {
        return Stream.of(
                Arguments.of("two divisions", "return a / b / c;", PARSED),
                Arguments.of("a division after a postfix increment", "x++ / 2;", PARSED),
                Arguments.of("a regular expression after return", "return /re/.test(s);", PARSED),
                Arguments.of("a regular expression after the closing parenthesis of an if is not read",
                        "if (x) /re/.test(y);", NOT_PARSED),
                Arguments.of("a regular expression after a closing brace on the next line",
                        "if (x) {}\n/re/.test(y);", Map.of("#f", 2)),
                Arguments.of("a slash inside a character class", "return /[/]/.test(s);", PARSED),
                Arguments.of("an escaped slash", "return /\\//.test(s);", PARSED),
                Arguments.of("a division after a type assertion in parentheses", "return (a as number) / 2;", PARSED),
                Arguments.of("a division after a non-null name", "return a! / 2 / 3;", PARSED),
                Arguments.of("a division after a non-null call", "return f()! / 2;", PARSED),
                Arguments.of("a regular expression after a negation", "return !/re/.test(s);", PARSED),
                Arguments.of("a regular expression after a negation behind an if is not read",
                        "if (ok) !/re/.test(s);", NOT_PARSED),
                Arguments.of("a division after a member named type", "return o.type / 2 / 3;", PARSED),
                Arguments.of("a division after a member named of", "return o.of / 2 / 3;", PARSED),
                Arguments.of("a division after a variable named module", "return module / 2 / 3;", PARSED),
                Arguments.of("a division after a variable named number", "const number = 4; return number / 2 / 1;",
                        PARSED),
                Arguments.of("a regular expression after typeof", "return typeof /re/.test(s);", PARSED),
                Arguments.of("a regular expression after yield", "yield /re/;", PARSED),
                Arguments.of("a division after a generic call", "return f<number>(x) / 2 / 3;", PARSED));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("strictness")
    void an_octal_literal_is_read_unless_a_directive_made_the_code_strict(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.ts", source));
    }

    static Stream<Arguments> strictness() {
        return Stream.of(
                Arguments.of("no directive", ts("var x = 0777;", "function f() {}"), PARSED),
                Arguments.of("a directive at the start of the file", ts("'use strict';", "var x = 0777;",
                        "function f() {}"), NOT_PARSED),
                Arguments.of("a directive at the start of a function", ts(
                        "function f() { 'use strict'; return 0777; }"), NOT_PARSED),
                Arguments.of("a double-quoted directive", ts(
                        "function f() { \"use strict\"; return 0777; }"), NOT_PARSED),
                Arguments.of("a function inside the function of a directive", ts(
                        "function f() { 'use strict'; function g() { return 0777; } }"), NOT_PARSED),
                Arguments.of("a string that is no directive", ts(
                        "function f() { a(); 'use strict'; return 0777; }"), PARSED),
                Arguments.of("a directive of an earlier function stays after its closing brace", ts(
                        "function f() { function g() { 'use strict'; } return 0777; }"), NOT_PARSED),
                Arguments.of("a directive in a block", ts(
                        "function f() { if (a) { 'use strict'; } return 0777; }"), NOT_PARSED),
                Arguments.of("a directive stays after the function with a function in it closed", ts(
                        "function a() { 'use strict'; function b() {} }", "var x = 0777;"), NOT_PARSED));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("bracesAndStartOfFile")
    void braces_in_templates_and_a_hashbang_are_told_by_where_they_stand(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.ts", source));
    }

    static Stream<Arguments> bracesAndStartOfFile() {
        return Stream.of(
                Arguments.of("an object literal in a template expression", ts(
                        "const s = `a${f({ a: 1 })}b`;", "function f() {}"), PARSED),
                Arguments.of("a template in a template expression", ts(
                        "const s = `a${`b${x}c`}d`;", "function f() { return { a: 1 }; }"), PARSED),
                Arguments.of("a hashbang after the first token", ts("a();", "#!/usr/bin/env node",
                        "function f() {}"), NOT_PARSED),
                Arguments.of("a regular expression as the first token", ts("/ab+c/.test(x);", "function f() {}"),
                        PARSED));
    }

    @Test
    void a_stray_closing_brace_is_a_syntax_error(@TempDir Path dir) throws Exception {
        assertEquals(List.of(notParsedWarning(dir, "src/broken.ts", "1:1", "no viable alternative at input '}'")),
                scoreBeside(dir, "src/broken.ts", ts("}", "function f() {}")).warnings());
    }

    @Test
    void a_hashbang_after_the_first_token_is_a_hash_and_no_hashbang(@TempDir Path dir) throws Exception {
        final String warning = scoreBeside(dir, "src/broken.ts", ts("a();", "#!/usr/bin/env node", "function f() {}"))
                .warnings().get(0);

        assertTrue(warning.contains("(mismatched input '#' expecting"), warning);
    }

    private static String beside(String... lines) {
        return ts(lines) + "function f() {}\n";
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("contextualWords")
    void a_contextual_word_is_a_keyword_only_where_it_is_one(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.ts", source));
    }

    static Stream<Arguments> contextualWords() {
        return Stream.of(
                Arguments.of("type-only imports", beside("import type { A } from \"m\";",
                        "import type * as ns from \"m\";", "import type D from \"m\";", "import type from \"m\";",
                        "import type, { B } from \"m\";", "import type from from \"m\";"), PARSED),
                Arguments.of("type names in an import list", beside("import { type C, b } from \"m\";",
                        "import { type as D2 } from \"m\";", "import { type \"s\" as F } from \"m\";",
                        "import { type } from \"m\";"), PARSED),
                Arguments.of("type-only specifiers with contextual words", beside("import { type as } from \"m\";",
                        "import { type as as x } from \"m\";", "export { type as as E };"), PARSED),
                Arguments.of("type-only exports", beside("export type { A };", "export type * from \"m\";",
                        "export { type G } from \"m\";", "export type T = number;"), PARSED),
                Arguments.of("ambient modules", beside("declare module \"m\" { }", "declare module m { }",
                        "module x { }", "module \"y\";"), PARSED),
                Arguments.of("ambient declarations and a name declare", beside("declare const c: number;",
                        "declare function d(): void;", "declare", "const e = 1;", "declare = 5;"), PARSED),
                Arguments.of("members of an interface", beside("interface I {", "    [key: string]: number;",
                        "    readonly [k: number]: string;", "    [Symbol.iterator](): void;",
                        "    readonly r: number;", "    readonly: string;", "    get total(): number;",
                        "    set total(v: number);", "    get: number;", "}"), PARSED),
                Arguments.of("mapped types and members of an object type", beside(
                        "type T = { [K in keyof X]: X[K] } & { +readonly [K in keyof X]?: X[K] }",
                        "    & { -readonly [K in keyof X]-?: X[K] } & { readonly [K in keyof X]: 1 }",
                        "    & { [k: string]: number } & { [Symbol.iterator](): void };"), PARSED),
                Arguments.of("tuple elements with and without labels", beside(
                        "type T = [a: string, b?: number, ...rest: boolean[]];", "type U = [string, number?];",
                        "type V = [x?: 1];"), PARSED),
                Arguments.of("type predicates", ts("function f(x: unknown): x is string { return true; }",
                        "function g(this: A): this is B { return true; }",
                        "function h(is: number): is is number { return true; }"),
                        Map.of("#f", 1, "#g", 1, "#h", 1)),
                Arguments.of("assertions", ts("function f(x: unknown): asserts x {}",
                        "function g(this: A): asserts this is B {}", "function h(x: unknown): asserts x is B {}"),
                        Map.of("#f", 1, "#g", 1, "#h", 1)),
                Arguments.of("modifiers of class members and members named like modifiers", ts(
                        "class A { readonly x = 1; static y = 2; static *gen() {} public static async m() {}",
                        "    accessor z = 1; declare w: number; abstract q(): void; static { } static() {}",
                        "    readonly() {} }", "function f() {}"),
                        Map.of("#A.gen", 1, "#A.m", 1, "#A.static", 1, "#A.readonly", 1, "#f", 1)),
                Arguments.of("a comparison chain that is no type argument list", beside("const x = a < b > c;"),
                        PARSED),
                Arguments.of("a name before class that is not abstract", beside("foo class X {}"), NOT_PARSED),
                Arguments.of("greater-than signs that are apart", beside("const x = a > > b;"), NOT_PARSED),
                Arguments.of("a word that is not type before an imported name", beside("import foo bar from \"m\";"),
                        NOT_PARSED),
                Arguments.of("a word that is not type before an export list", beside("export foo { A };"),
                        NOT_PARSED),
                Arguments.of("a word that is not type before a name in an import list",
                        beside("import { foo B } from \"m\";"), NOT_PARSED),
                Arguments.of("a word that is not module before a string", beside("foo \"m\" { }"), NOT_PARSED),
                Arguments.of("a word that is not is after the name of a predicate", beside("function g(): A b {}"),
                        NOT_PARSED),
                Arguments.of("a word that is not implements after a class", beside("class A foo B {}"), NOT_PARSED),
                Arguments.of("a word that is not namespace after export as", beside("export as foo Bar;"),
                        NOT_PARSED),
                Arguments.of("a word that is not declare before a name", beside("declare foo x;"), NOT_PARSED));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lineBreaks")
    void a_line_break_before_a_postfix_operator_ends_the_statement(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.ts", source));
    }

    static Stream<Arguments> lineBreaks() {
        return Stream.of(
                Arguments.of("a line terminator", beside("let a = 1, b = 2;", "a", "++b;"), PARSED),
                Arguments.of("a comment with a line terminator", beside("let a = 1, b = 2;", "a /* c", " */++b;"),
                        PARSED),
                Arguments.of("a comment with a line terminator and a space", beside("let a = 1, b = 2;",
                        "a /* c", " */ ++b;"), PARSED),
                Arguments.of("a single-line comment", beside("let a = 1, b = 2;", "a // c", "++b;"), PARSED),
                Arguments.of("a comment without a line terminator", beside("let a = 1, b = 2;", "a /* c */ ++b;"),
                        NOT_PARSED));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"number", "string", "boolean", "bigint", "symbol", "object", "any", "unknown", "never",
            "undefined"})
    void a_keyword_type_ends_at_less_than(String keyword, @TempDir Path dir) throws Exception {
        assertEquals(PARSED, complexities(dir, "src/a.ts", lessThanAfterAsType(keyword)));
    }

    @Test
    void a_type_name_opens_type_arguments_as_in_tsc(@TempDir Path dir) throws Exception {
        assertEquals(NOT_PARSED, complexities(dir, "src/a.ts", lessThanAfterAsType("Foo")));
    }

    private static String lessThanAfterAsType(String type) {
        return ts(
                "function f(a: any, b: any) {",
                "    return a as " + type + " < b;",
                "}");
    }

    private static ScoringResult scoreBeside(Path dir, String file, String source) throws Exception {
        return IstanbulProject.at(dir).file("src/one.ts", ONE).istanbul(THIN_COVERAGE).file(file, source)
                .istanbul().score(30.0);
    }

    private static String notParsedWarning(Path dir, String file, String position, String reason) {
        return "fast-crap: cannot parse " + dir.resolve(file) + ":" + position + " (" + reason
                + "); scored as 10 x the threshold -- exclude it with --exclude";
    }

    @Test
    void a_file_with_a_syntax_error_is_one_row_and_the_other_files_are_scored(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/broken.ts", "function ( \n");

        final MethodScore broken = ScoreRows.row(result, dir.resolve("src/broken.ts") + " (not parsed)");
        assertEquals(0, broken.complexity());
        assertEquals(0.0, broken.coverage());
        assertEquals(300.0, broken.crap());
        assertEquals(10.0, broken.crapLoad());
        assertEquals(dir.resolve("src/broken.ts").toString(), broken.id().file());
        assertEquals(List.of(notParsedWarning(dir, "src/broken.ts", "1:1",
                "no viable alternative at input 'function'")), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    private static String nested(String open, String close, int depth, String inner) {
        return open.repeat(depth) + inner + close.repeat(depth);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tooDeep")
    void five_hundred_nested_levels_parse_and_the_next_one_is_not_parsed(String label, String prefix, String open,
            String close, String inner, String position, @TempDir Path dir) throws Exception {
        assertEquals(List.of(), scoreBeside(dir.resolve("a"), "src/deep.ts",
                prefix + nested(open, close, 500, inner) + ";").warnings());
        assertEquals(List.of(notParsedWarning(dir.resolve("b"), "src/deep.ts", position,
                "nested more than 500 levels deep")),
                scoreBeside(dir.resolve("b"), "src/deep.ts", prefix + nested(open, close, 501, inner) + ";")
                        .warnings());
    }

    static Stream<Arguments> tooDeep() {
        return Stream.of(
                Arguments.of("parentheses", "const b = ", "(", ")", "1", "1:511"),
                Arguments.of("brackets", "const b = ", "[", "]", "1", "1:511"),
                Arguments.of("braces", "", "{", "}", "", "1:501"),
                Arguments.of("template expressions", "const b = ", "`${", "}`", "1", "1:1512"));
    }

    @Test
    @Timeout(10)
    void ten_thousand_nested_parentheses_are_one_not_parsed_row_and_no_error_escapes(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/deep.ts",
                "const b = " + nested("(", ")", 10_000, "1") + ";");

        assertEquals(List.of(notParsedWarning(dir, "src/deep.ts", "1:511", "nested more than 500 levels deep")),
                result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    @Test
    @Timeout(10)
    void a_file_that_passes_the_guard_and_overflows_the_parser_is_one_not_parsed_row(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/deep.ts", "x = " + "!".repeat(100_000) + "a;");

        assertEquals(List.of(notParsedWarning(dir, "src/deep.ts", "1:1", "nested too deeply")), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    @Test
    @Timeout(10)
    void type_arguments_pass_the_guard(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/deep.ts",
                "let v: " + "Array<".repeat(10_000) + "number" + ">".repeat(10_000) + ";\nfunction f() {}\n");

        assertEquals(List.of(notParsedWarning(dir, "src/deep.ts", "1:1", "nested too deeply")), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("quietReads")
    void reading_a_source_prints_nothing(String label, String source, @TempDir Path dir) throws Exception {
        final PrintStream out = System.out;
        final PrintStream err = System.err;
        final ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(printed, true, StandardCharsets.UTF_8));
        final Map<String, Integer> rows;
        try {
            rows = complexities(dir, "src/a.ts", source);
        } finally {
            System.setOut(out);
            System.setErr(err);
        }

        assertEquals("", printed.toString(StandardCharsets.UTF_8));
        assertEquals(Map.of("#f", 1), rows);
    }

    static Stream<Arguments> quietReads() {
        return Stream.of(
                Arguments.of("a character no lexer rule names is dropped and the file parses",
                        ts("function f() { return 1; } \u00a7")),
                Arguments.of("a less-than sign that opens no type arguments",
                        ts("function f(a, b) { return a < b; }")));
    }

    private static String block(int i) {
        return ts(
                "export interface Shape" + i + "<T = unknown, K extends keyof T = keyof T> "
                        + "{ id: number; get(key: K): T[K]; }",
                "type Mapped" + i + "<T> = { readonly [P in keyof T]?: T[P] extends Function ? never : T[P] };",
                "type Cond" + i + "<T> = T extends string ? 'a' : T extends number ? 'b' : never;",
                "export class Cart" + i + "<T = Item> extends Base<T> implements Shape" + i + "<T> {",
                "    private readonly items: Array<Map<string, T>> = [];",
                "    constructor(public id: number, private tax: number = 0) { super(); }",
                "    add(x: number): void;",
                "    add(x: string): void;",
                "    add(x: number | string): void { if (typeof x === 'number' && x > 0) { this.tax += x; } }",
                "    total(): number {",
                "        return this.items.length > 0 "
                        + "? this.items.map((i): number => i.size).reduce((a, b) => a + b, 0) : 0;",
                "    }",
                "    first(): T | undefined { return this.items[0]?.get('k') as T | undefined; }",
                "    compare(a: number, b: number, c: number, d: number): boolean {",
                "        if (a < b && c > d) { return true; }",
                "        return g(a < b, c > (d));",
                "    }",
                "    pick<K extends keyof T>(k: K): T[K] {",
                "        const r = f<number>(1) ?? 0;",
                "        return (this as any)[k] satisfies T[K];",
                "    }",
                "    pending(a: boolean, b: number, c: number, d: number) { return a ? (b) : c => d; }",
                "}");
    }

    private static final int ROWS_PER_BLOCK = 10;

    @Test
    @Timeout(5)
    void a_file_of_five_thousand_lines_scores_in_under_five_seconds(@TempDir Path dir) throws Exception {
        final int blocks = 5000 / block(0).split("\n").length + 1;
        final String source = IntStream.range(0, blocks).mapToObj(TypeScriptScoringTest::block)
                .collect(Collectors.joining());

        final Map<String, Integer> rows = complexities(dir, "src/a.ts", source);

        assertEquals(blocks * ROWS_PER_BLOCK, rows.size());
        assertEquals(List.of(), rows.keySet().stream().filter(name -> name.contains("not parsed")).toList());
    }

    private static String zodShaped(int i) {
        return ts(
                "export class ZodThing" + i + "<T extends string = string> extends ZodType<T, ZodThingDef, T> {",
                "  readonly kind: string = \"thing\";",
                "  readonly code: string = \"invalid_string\";",
                "  readonly note: string = \"checks run in order\";",
                "  _parse(input: ParseInput): ParseReturnType<T> {",
                "    if (this._def.coerce) {",
                "      input.data = String(input.data);",
                "    }",
                "    for (const check of this._def.checks) {",
                "      if (check.kind === \"min\") {",
                "        if (input.data.length < check.value) {",
                "          addIssueToContext(ctx, { code: ZodIssueCode.too_small, minimum: check.value });",
                "        }",
                "      } else if (check.kind === \"email\") {",
                "        if (!emailRegex" + i + ".test(input.data)) {",
                "          addIssueToContext(ctx, { validation: \"email\", code: ZodIssueCode.invalid_string });",
                "        }",
                "      } else if (check.kind === \"regex\") {",
                "        if (!check.regex.test(input.data)) {",
                "          addIssueToContext(ctx, { validation: \"regex\", code: ZodIssueCode.invalid_string });",
                "        }",
                "      }",
                "    }",
                "    return { status: status.value, value: input.data };",
                "  }",
                "  email(message?: errorUtil.ErrMessage) { return this._addCheck({ kind: \"email\", message }); }",
                "  min(length: number, message?: errorUtil.ErrMessage) { return this._addCheck({ kind: \"min\" }); }",
                "  max(length: number, message?: errorUtil.ErrMessage) { return this._addCheck({ kind: \"max\" }); }",
                "  uuid(message?: errorUtil.ErrMessage) { return this._addCheck({ kind: \"uuid\", message }); }",
                "  trim() { return new ZodThing" + i + "({ ...this._def, checks: [{ kind: \"trim\" }] }); }",
                "  get isEmail() { return !!this._def.checks.find((ch) => ch.kind === \"email\"); }",
                "  get isUUID() { return !!this._def.checks.find((ch) => ch.kind === \"uuid\"); }",
                "  static create = (params?: RawCreateParams): ZodThing" + i + " => { return new ZodThing" + i
                        + "({ checks: [], typeName: \"ZodThing\", ...processCreateParams(params) }); };",
                "}",
                "const emailRegex" + i + " = /^[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)*$/i;",
                "const uuidRegex" + i + " = /^[0-9a-fA-F]{8}\\b-[0-9a-fA-F]{4}\\b-[0-9a-fA-F]{12}$/i;",
                "const cuidRegex" + i + " = /^c[^\\s-]{8,}$/i;",
                "const ulidRegex" + i + " = /^[0-9A-HJKMNP-TV-Z]{26}$/;",
                "const datetimeRegex" + i + " = /^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$/;",
                "const nanoidRegex" + i + " = /^[a-z0-9_-]{21}$/i;",
                "const jwtRegex" + i + " = /^[A-Za-z0-9-_]+\\.[A-Za-z0-9-_]+\\.[A-Za-z0-9-_]*$/;",
                "const durationRegex" + i + " = /^[-+]?P(?!$)(?:(?:[-+]?\\d+Y)|(?:[-+]?\\d+[.,]\\d+Y$))?$/;",
                "const emojiRegex" + i + " = /^(\\p{Extended_Pictographic}|\\p{Emoji_Component})+$/u;");
    }

    private static final int LARGE_FILE_BOUND_MS = 700;

    private static final int LARGE_FILE_BLOCKS = 67;

    private static final int FUNCTIONS_PER_ZOD_SHAPED_BLOCK = 11;

    @Test
    void a_large_file_lexes_in_linear_time(@TempDir Path dir) throws Exception {
        complexities(dir.resolve("warm"), "src/a.ts", zodShaped(0));
        final String source = IntStream.range(0, LARGE_FILE_BLOCKS).mapToObj(TypeScriptScoringTest::zodShaped)
                .collect(Collectors.joining());

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(LARGE_FILE_BOUND_MS),
                () -> complexities(dir, "src/b.ts", source));

        assertEquals(LARGE_FILE_BLOCKS * FUNCTIONS_PER_ZOD_SHAPED_BLOCK, rows.size());
    }

    private static String callbacksNested(int depth) {
        return "Observable.prototype[buffer] = function () {\n"
                + IntStream.range(0, depth).mapToObj(i -> "subscribe(this, { next: (v" + i + ") => {\n")
                        .collect(Collectors.joining())
                + "x();\n" + "} });\n".repeat(depth) + "};\n";
    }

    private static final int SLOW_SHAPE_BOUND_MS = 2000;

    @ParameterizedTest(name = "{0}")
    @MethodSource("slowShapes")
    void a_slow_shape_parses_in_under_two_seconds(String label, String source, int expectedRows, @TempDir Path dir)
            throws Exception {
        complexities(dir.resolve("warm"), "src/a.ts", ONE);

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(SLOW_SHAPE_BOUND_MS),
                () -> complexities(dir, "src/b.ts", source));

        assertEquals(expectedRows, rows.size());
        assertEquals(List.of(), rows.keySet().stream().filter(name -> name.contains("not parsed")).toList());
    }

    static Stream<Arguments> slowShapes() {
        return Stream.of(
                Arguments.of("a function assigned to an index, with callbacks nested four deep", callbacksNested(4), 5),
                Arguments.of("a chain of two thousand comparisons",
                        "const x = " + "a < ".repeat(2000) + "b;\nfunction f() {}\n", 1));
    }

    @Test
    @Timeout(5)
    void one_expression_spanning_three_thousand_lines_scores_in_under_five_seconds(@TempDir Path dir)
            throws Exception {
        final int callbacks = 200;
        final String filler = IntStream.range(0, 13)
                .mapToObj(i -> "const v" + i + ": number = a.n < b ? 1 : 2;\n").collect(Collectors.joining());
        final String source = "createRule({\n    meta: { type: 'problem' },\n    create(context) {\n"
                + "        return {\n            'X'(node: T): void {\n"
                + ("register<A<B>>((a: A<B>, b?: C): D => {\n" + filler).repeat(callbacks)
                + "});\n".repeat(callbacks) + "            },\n        };\n    },\n});\n";

        final Map<String, Integer> rows = complexities(dir, "src/a.ts", source);

        assertEquals(callbacks + 2, rows.size());
        assertEquals(List.of(), rows.keySet().stream().filter(name -> name.contains("not parsed")).toList());
    }

    @Test
    @Timeout(5)
    void generated_code_with_ten_thousand_members_parses(@TempDir Path dir) throws Exception {
        final String union = IntStream.range(0, 10_000).mapToObj(i -> "'a" + i + "'")
                .collect(Collectors.joining(" | ", "type Icon = ", ";\n"));
        final String members = IntStream.range(0, 10_000).mapToObj(i -> "A" + i + " = " + i)
                .collect(Collectors.joining(",\n    ", "enum Big {\n    ", ",\n}\n"));

        assertEquals(Map.of("#f", 1), complexities(dir, "src/a.ts", union + members + "function f() {}\n"));
    }
}
