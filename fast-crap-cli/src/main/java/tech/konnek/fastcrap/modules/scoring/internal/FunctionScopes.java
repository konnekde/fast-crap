package tech.konnek.fastcrap.modules.scoring.internal;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.*;
import java.util.function.Consumer;

/**
 * What the JavaScript and the TypeScript function collectors share: the functions found so far, the frame of the
 * function being read (container, name, complexity), the container of the class being read, and the name a function
 * or class expression takes from what it is assigned to. The visits stay in the collectors, one per grammar.
 */
public final class FunctionScopes {

    public static final Set<String> LOGICAL_ASSIGNMENTS = Set.of("&&=", "||=", "??=");

    public static final String GET_PREFIX = "get ";

    public static final String SET_PREFIX = "set ";

    public static final String FUNCTION = "$function";

    public static final String ARROW = "$arrow";

    public static final String DEFAULT_EXPORT = "default";

    private static final String UNNAMED_CLASS = "$class@";

    private final List<SourceFunction> found = new ArrayList<>();

    private final String path;

    private final Consumer<ParseTree> visit;

    private Frame frame;

    private String classContainer;

    private Assigned assigned;

    public FunctionScopes(String path, Consumer<ParseTree> visit) {
        this.path = path;
        this.visit = visit;
        this.frame = new Frame(path, "");
        this.classContainer = path;
    }

    public List<SourceFunction> functions() {
        return SameNameFunctions.apart(found);
    }

    public String container() {
        return frame.container;
    }

    public String classContainer() {
        return classContainer;
    }

    /** The container of something named {@code simple} in this file, as of a class or a namespace. */
    public String under(String simple) {
        return path + "#" + simple;
    }

    public void count() {
        count(1);
    }

    public void count(int decisions) {
        frame.complexity += decisions;
    }

    public String chained(String name) {
        return frame.name.isEmpty() ? name : frame.name + "." + name;
    }

    public static String plain(String text) {
        final boolean quoted = text.length() > 1 && (text.charAt(0) == '\'' || text.charAt(0) == '"');
        return quoted ? text.substring(1, text.length() - 1) : text;
    }

    /** The name a class expression takes: its own, else what it is assigned to, else its line. */
    public String classSimple(ParserRuleContext own, ParserRuleContext ctx) {
        final Assigned name = takeAssigned();
        if (own != null) {
            return own.getText();
        }
        return name == null ? UNNAMED_CLASS + ctx.getStart().getLine() : name.simple();
    }

    /** Reads {@code value}, which takes the name {@code simple} when it is {@code unnamed}. */
    public void named(String simple, boolean member, boolean unnamed, ParseTree value) {
        if (unnamed) {
            assigned = new Assigned(simple, member);
        }
        visit.accept(value);
        assigned = null;
    }

    /** Runs {@code body} in a fresh frame, so that what it counts is no function's; returns what it counted. */
    public int inFrame(String container, String name, Runnable body) {
        final Frame outer = frame;
        final Frame own = new Frame(container, name);
        frame = own;
        body.run();
        frame = outer;
        return own.complexity;
    }

    /** Reads a class static block: no function of its own, so what it counts is nobody's. */
    public Void inStaticBlock(ParseTree block) {
        inFrame(classContainer, "static", () -> visit.accept(block));
        return null;
    }

    public void inClass(String container, Runnable body) {
        final String outer = classContainer;
        classContainer = container;
        body.run();
        classContainer = outer;
    }

    /** Reads a function that has no name of its own; returns null, what a visit returns. */
    public Void inUnnamedFunction(ParserRuleContext ctx, String kind, ParseTree parameters, ParseTree body) {
        final Assigned name = takeAssigned();
        if (name == null) {
            return inFunction(ctx, frame.container, frame.name + kind + "@" + ctx.getStart().getLine(), parameters,
                    body);
        }
        return name.member() ? inFunction(ctx, classContainer, name.simple(), parameters, body)
                : inFunction(ctx, frame.container, chained(name.simple()), parameters, body);
    }

    /** Reads a function and records it; returns null, what a visit returns. */
    public Void inFunction(ParserRuleContext whole, String container, String name, ParseTree parameters,
            ParseTree body) {
        if (parameters != null) {
            inFrame(container, name, () -> visit.accept(parameters));
        }
        final int complexity = inFrame(container, name, () -> visit.accept(body));
        found.add(new SourceFunction(container, name, display(container, name), position(whole.getStart()),
                position(whole.getStop()), complexity, path));
        return null;
    }

    /** The name the expression about to be read takes, if any; the next expression takes none. */
    private Assigned takeAssigned() {
        final Assigned taken = assigned;
        assigned = null;
        return taken;
    }

    private String display(String container, String name) {
        return container + (container.equals(path) ? "#" : ".") + name;
    }

    private static Position position(Token token) {
        return new Position(token.getLine(), token.getCharPositionInLine() + 1);
    }

    /** What a function or class expression is assigned to: its name, and whether it is a class member. */
    private record Assigned(String simple, boolean member) {
    }

    private static final class Frame {

        private final String container;

        private final String name;

        private int complexity = 1;

        Frame(String container, String name) {
            this.container = container;
            this.name = name;
        }
    }
}
