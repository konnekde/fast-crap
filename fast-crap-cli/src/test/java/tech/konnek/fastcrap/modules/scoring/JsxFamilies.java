package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.params.provider.Arguments;

import java.util.Map;
import java.util.stream.Stream;

/**
 * The JSX constructs a component body holds, as rows {@code (label, body lines, expected rows)} for a function
 * {@code f}: shared by the JavaScript and the TypeScript tests, which wrap them in a plain and a typed function.
 */
final class JsxFamilies {

    static final Map<String, Integer> F = Map.of("#f", 1);

    private static final Map<String, Integer> TWO = Map.of("#f", 2);

    private JsxFamilies() {
    }

    static Arguments jsx(String label, Map<String, Integer> expected, String... body) {
        return Arguments.of(label, body, expected);
    }

    static Stream<Arguments> families() {
        return Stream.of(
                jsx("elements", Map.of("#f", 1, "#f$arrow@7", 1),
                        "const a = <div></div>;",
                        "const b = <X/>;",
                        "const c = <X />;",
                        "const d = <A.B></A.B>;",
                        "const e = [<var></var>, <switch></switch>, <symbol></symbol>, <my-element></my-element>];",
                        "h(() => <b/>);",
                        "h(<b/>);",
                        "h(a, <b/>);",
                        "return <b/>;",
                        "return (",
                        "  <div>",
                        "    <span></span>",
                        "  </div>",
                        ");"),
                jsx("fragments", F,
                        "const a = <></>;",
                        "const b = <>a<b/></>;",
                        "const c = <React.Fragment key={k}></React.Fragment>;"),
                jsx("attributes", Map.of("#f", 1, "#f$arrow@9", 1),
                        "const a = <X href=\"x\" title='y' path=\"C:\\\" disabled data-id=\"1\" aria-label=\"l\" />;",
                        "const b = <X xlink:href=\"u\" class=\"a\" for=\"b\" />;",
                        "const c = <X icon={<Icon/>} className={`btn ${a}`} {...b} /* c */ id=\"i\"></X>;",
                        "const d = <X",
                        "  a=\"1\" // c",
                        "  b=\"2\"",
                        "/>;",
                        "const e = <X onClick={() => h()} />;"),
                jsx("an element in an attribute, then children and the closing tag", F,
                        "const a = <Tooltip title={<span>Hi</span>}>x</Tooltip>;"),
                jsx("a render prop", Map.of("#f", 1, "#f$arrow@2", 1),
                        "const a = <List renderItem={i => <li>{i}</li>}>a</List>;"),
                jsx("children", F,
                        "const a = <div>text {k} more</div>;",
                        "const b = <div>{/* c */}</div>;",
                        "const c = <div>{...xs}</div>;"),
                jsx("expression containers", Map.of("#f", 1, "#f$arrow@3", 1),
                        "const a = <X style={{ color: 'red' }} dangerouslySetInnerHTML={{ __html: h }} "
                                + "disabled={k > 0} {...{ a: 1 }} />;",
                        "const b = <X onClick={() => { h(); }} />;",
                        "const c = `x ${<b>{`y ${a}`}</b>} w`;"),
                jsx("JSX text is not code", F,
                        "const a = <p>Don't say \"hi\" at http://x /* no comment and a ` tick</p>;",
                        "const b = <p>costs ${k} &nbsp; &amp; &#123;</p>;",
                        "const c = <p>{a}/{b}</p>;",
                        "const d = <p>{a} // b</p>;"));
    }

    /** Components and what their rows are called, as {@code (label, source, expected rows)}. */
    static Stream<Arguments> componentNames() {
        return Stream.of(
                Arguments.of("an arrow component takes its name", "const Menu = () => <nav/>;\n",
                        Map.of("#Menu", 1)),
                Arguments.of("a class component's render", "class Menu extends React.Component {\n"
                        + "  render() { return <nav/>; }\n}\n", Map.of("#Menu.render", 1)),
                Arguments.of("a default export", "export default () => <div/>;\n", Map.of("#default", 1)),
                Arguments.of("two inline handlers on one line are told apart by column", "function Menu() {\n"
                        + "  return <nav onClick={() => a()} onBlur={() => b()} />;\n}\n",
                        Map.of("#Menu", 1, "#Menu$arrow@2:24", 1, "#Menu$arrow@2:43", 1)),
                Arguments.of("a wrapped component is unnamed", "const Menu = memo(() => <nav/>);\n",
                        Map.of("#$arrow@1", 1)));
    }

    /** What a component body adds to the complexity of {@code f}, as {@code (label, body lines, expected rows)}. */
    static Stream<Arguments> complexity() {
        return Stream.of(
                jsx("&& in a child", TWO, "return <div>{open && <Menu/>}</div>;"),
                jsx("?: in a child", TWO, "return <div>{a ? <A/> : <B/>}</div>;"),
                jsx("|| in a child", TWO, "return <div>{a || <X/>}</div>;"),
                jsx("?? in a child", TWO, "return <div>{a ?? <X/>}</div>;"),
                jsx("?: after return", TWO, "return a ? <A/> : <B/>;"),
                jsx("a regular expression in an optional call", TWO, "return a?.(/x/);"),
                jsx("a tag in an optional call", TWO, "return a?.(<b/>);"),
                jsx("a comparison before && in a child", TWO, "return <div>{a < b && <X/>}</div>;"),
                jsx("a regular expression before && in a child", TWO, "return <div>{/a/.test(s) && <b/>}</div>;"),
                jsx("a .map arrow is a row of its own and its && counts for the arrow only",
                        Map.of("#f", 1, "#f$arrow@3", 2),
                        "return <ul>",
                        "  {xs.map(x => <li key={x}>{x.ok && <b/>}</li>)}",
                        "</ul>;"),
                jsx("|| in an attribute", TWO, "return <button disabled={!ok || busy} />;"),
                jsx("?. in an attribute", TWO, "return <b title={u?.name} />;"),
                jsx("?? in an attribute", TWO, "return <b value={v ?? ''} />;"),
                jsx("?: in a template in an attribute", TWO,
                        "return <b className={`btn ${active ? 'on' : 'off'}`} />;"),
                jsx("?: in an object in an attribute", TWO, "return <b style={{ color: a ? 'r' : 'b' }} />;"),
                jsx("only code counts", F,
                        "return <p title=\"a && b ? c : d\">Tom && Jerry || if (x) ? :</p>;"));
    }

    /**
     * Malformed JSX, as {@code (label, source, position of the first error, JavaScript's reason, TypeScript's
     * reason)}.
     */
    static Stream<Arguments> malformed() {
        return Stream.of(
                Arguments.of("an attribute string that never ends", "const a = <div title=\"abc", "1:22",
                        "token recognition error at: '\"abc'", "token recognition error at: '\"abc'"),
                Arguments.of("an expression that never ends", "const a = <div>{x", "1:18",
                        "mismatched input '<EOF>' expecting {'[', '(', JsxCloseBrace, '=', '?', '?.', '.', '++', '--', "
                                + "'+', '-', '*', '/', '%', '**', '??', '>>', '<<', '>>>', '<', '>', '<=', '>=', '==', "
                                + "'!=', '===', '!==', '&', '^', '|', '&&', '||', '*=', '/=', '%=', '+=', '-=', '<<=', "
                                + "'>>=', '>>>=', '&=', '^=', '|=', '**=', '??=', '&&=', '||=', 'instanceof', 'in', "
                                + "BackTick}",
                        "mismatched input '<EOF>' expecting {TypeOpen, InstantiationOpen, '[', '(', JsxCloseBrace, "
                                + "'=', '?', '?.', '.', '++', '--', '+', '-', '!', '*', '/', '%', '**', '??', '<<', "
                                + "'<', '>', '<=', '>=', '==', '!=', '===', '!==', '&', '^', '|', '&&', '||', '*=', "
                                + "'/=', '%=', '+=', '-=', '<<=', '>>=', '>>>=', '&=', '^=', '|=', '**=', '??=', "
                                + "'&&=', '||=', 'instanceof', 'in', 'as', 'satisfies', BackTick}"),
                Arguments.of("a bare > in text", "const a = <div>a > b</div>;", "1:18",
                        "token recognition error at: '>'", "token recognition error at: '>'"),
                Arguments.of("a bare } in text", "const a = <div>a } b</div>;", "1:18",
                        "token recognition error at: '}'", "token recognition error at: '}'"));
    }

    static String nestedElements(int depth) {
        return "const a = " + "<div>".repeat(depth) + "</div>".repeat(depth) + ";";
    }

    private static String nestedExpressions(int depth) {
        return "const a = " + "<a>{".repeat(depth) + "<b/>" + "}</a>".repeat(depth) + ";";
    }

    /** JSX nested too deep, as {@code (label, source, position of the tag or brace that passes 500 levels)}. */
    static Stream<Arguments> tooDeep() {
        return Stream.of(
                Arguments.of("501 nested elements", nestedElements(501), "1:2511"),
                Arguments.of("501 nested elements, each holding the next in braces", nestedExpressions(501), "1:1011"),
                Arguments.of("10 000 nested elements", nestedElements(10_000), "1:2511"));
    }

    static final int COMPONENT_BLOCKS = 150;

    static final int FUNCTIONS_PER_COMPONENT_BLOCK = 4;

    /** A block of components shaped like an application's: tags, attributes, text, arrows and ternaries. */
    static String componentBlock(int i) {
        return String.join("\n",
                "export function Card" + i + "({ items, open, user }) {",
                "  const label = open ? 'open' : 'closed';",
                "  return (",
                "    <section className=\"card\" data-id=\"" + i + "\" aria-label={label}>",
                "      <h2 title='Say \"hi\"'>Don't stop // not a comment /* nor this */ at http://x.y/z</h2>",
                "      {open && <Menu items={items} onPick={(x) => pick" + i + "(x)} />}",
                "      <ul>",
                "        {items.map((item) => <li key={item.id} className={item.ok ? 'on' : 'off'}>{item.name}</li>)}",
                "      </ul>",
                "      <p>{user?.name ?? 'anonymous'} / {items.length} items, {`${label} ${i}`}</p>",
                "    </section>",
                "  );",
                "}",
                "export const Row" + i + " = ({ row }) => <tr><td>{row.a / row.b / 2}</td><td>a &lt; b</td></tr>;",
                "const re" + i + " = /^[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+$/i;",
                "");
    }
}
