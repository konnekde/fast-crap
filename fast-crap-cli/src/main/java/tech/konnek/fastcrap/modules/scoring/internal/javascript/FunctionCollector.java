package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import tech.konnek.fastcrap.modules.scoring.internal.Position;
import tech.konnek.fastcrap.modules.scoring.internal.SameNameFunctions;
import tech.konnek.fastcrap.modules.scoring.internal.SourceFunction;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

final class FunctionCollector extends JavaScriptParserBaseVisitor<Void> {

    private static final Set<String> LOGICAL_ASSIGNMENTS = Set.of("&&=", "||=", "??=");

    private static final String GET = "get ";

    private static final String SET = "set ";

    private final List<SourceFunction> found = new ArrayList<>();

    private final String path;

    private Frame frame;

    private String classContainer;

    private Assigned assigned;

    FunctionCollector(String path) {
        super();
        this.path = path;
        this.frame = new Frame(path, "");
        this.classContainer = path;
    }

    List<SourceFunction> functions() {
        return SameNameFunctions.apart(found);
    }

    @Override
    public Void visitFunctionDeclaration(JavaScriptParser.FunctionDeclarationContext ctx) {
        return inFunction(ctx, frame.container, chained(ctx.identifier().getText()), ctx.formalParameterList(),
                ctx.functionBody());
    }

    @Override
    public Void visitAnonymousFunctionDecl(JavaScriptParser.AnonymousFunctionDeclContext ctx) {
        return inUnnamedFunction(ctx, "$function", ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitArrowFunction(JavaScriptParser.ArrowFunctionContext ctx) {
        return inUnnamedFunction(ctx, "$arrow", ctx.arrowFunctionParameters(), ctx.arrowFunctionBody());
    }

    @Override
    public Void visitVariableDeclaration(JavaScriptParser.VariableDeclarationContext ctx) {
        final JavaScriptParser.IdentifierContext name = ctx.assignable().identifier();
        return name == null || ctx.singleExpression() == null ? visitChildren(ctx)
                : named(name.getText(), false, ctx.singleExpression());
    }

    @Override
    public Void visitAssignmentExpression(JavaScriptParser.AssignmentExpressionContext ctx) {
        return ctx.singleExpression(0) instanceof JavaScriptParser.IdentifierExpressionContext name
                ? named(name.getText(), false, ctx.singleExpression(1)) : visitChildren(ctx);
    }

    @Override
    public Void visitPropertyExpressionAssignment(JavaScriptParser.PropertyExpressionAssignmentContext ctx) {
        return named(plain(ctx.propertyName().getText()), false, ctx.singleExpression());
    }

    @Override
    public Void visitExportDefaultDeclaration(JavaScriptParser.ExportDefaultDeclarationContext ctx) {
        return named("default", false, ctx.singleExpression());
    }

    @Override
    public Void visitFunctionProperty(JavaScriptParser.FunctionPropertyContext ctx) {
        return inFunction(ctx, frame.container, chained(plain(ctx.propertyName().getText())),
                ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitPropertyGetter(JavaScriptParser.PropertyGetterContext ctx) {
        return inFunction(ctx, frame.container, chained(GET + plain(ctx.getter().classElementName().getText())),
                null, ctx.functionBody());
    }

    @Override
    public Void visitPropertySetter(JavaScriptParser.PropertySetterContext ctx) {
        return inFunction(ctx, frame.container, chained(SET + plain(ctx.setter().classElementName().getText())),
                ctx.formalParameterArg(), ctx.functionBody());
    }

    @Override
    public Void visitIfStatement(JavaScriptParser.IfStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitDoStatement(JavaScriptParser.DoStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitWhileStatement(JavaScriptParser.WhileStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitForStatement(JavaScriptParser.ForStatementContext ctx) {
        return hasCondition(ctx) ? counted(ctx) : visitChildren(ctx);
    }

    @Override
    public Void visitForInStatement(JavaScriptParser.ForInStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitForOfStatement(JavaScriptParser.ForOfStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitLogicalAndExpression(JavaScriptParser.LogicalAndExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitLogicalOrExpression(JavaScriptParser.LogicalOrExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitTernaryExpression(JavaScriptParser.TernaryExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitCoalesceExpression(JavaScriptParser.CoalesceExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitAssignmentOperatorExpression(JavaScriptParser.AssignmentOperatorExpressionContext ctx) {
        return LOGICAL_ASSIGNMENTS.contains(ctx.assignmentOperator().getText()) ? counted(ctx) : visitChildren(ctx);
    }

    @Override
    public Void visitMemberDotExpression(JavaScriptParser.MemberDotExpressionContext ctx) {
        return ctx.QuestionMarkDot() == null ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitMemberIndexExpression(JavaScriptParser.MemberIndexExpressionContext ctx) {
        return ctx.QuestionMarkDot() == null ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitArgumentsExpression(JavaScriptParser.ArgumentsExpressionContext ctx) {
        return ctx.QuestionMarkDot() == null ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitCaseBlock(JavaScriptParser.CaseBlockContext ctx) {
        frame.complexity += caseTargets(ctx);
        return visitChildren(ctx);
    }

    private static boolean hasCondition(JavaScriptParser.ForStatementContext ctx) {
        return ctx.getChild(ctx.children.indexOf(ctx.SemiColon(0)) + 1)
                instanceof JavaScriptParser.ExpressionSequenceContext;
    }

    private static int caseTargets(JavaScriptParser.CaseBlockContext ctx) {
        int targets = 0;
        boolean pending = false;
        for (ParserRuleContext clause : clauses(ctx)) {
            pending |= clause instanceof JavaScriptParser.CaseClauseContext;
            if (clause.getRuleContext(JavaScriptParser.StatementListContext.class, 0) != null) {
                targets += pending ? 1 : 0;
                pending = false;
            }
        }
        return pending ? targets + 1 : targets;
    }

    private static List<ParserRuleContext> clauses(JavaScriptParser.CaseBlockContext ctx) {
        return ctx.children.stream().flatMap(child -> child instanceof JavaScriptParser.CaseClausesContext group
                ? group.caseClause().stream().map(ParserRuleContext.class::cast) : Stream.of(child))
                .filter(ParserRuleContext.class::isInstance).map(ParserRuleContext.class::cast).toList();
    }

    private Void counted(ParserRuleContext ctx) {
        frame.complexity++;
        return visitChildren(ctx);
    }

    @Override
    public Void visitClassDeclaration(JavaScriptParser.ClassDeclarationContext ctx) {
        return inClass(ctx.identifier().getText(), ctx);
    }

    @Override
    public Void visitClassExpression(JavaScriptParser.ClassExpressionContext ctx) {
        final Assigned name = assigned;
        assigned = null;
        if (ctx.identifier() != null) {
            return inClass(ctx.identifier().getText(), ctx);
        }
        return inClass(name == null ? "$class@" + ctx.getStart().getLine() : name.simple, ctx);
    }

    @Override
    public Void visitClassElement(JavaScriptParser.ClassElementContext ctx) {
        if (ctx.methodDefinition() != null) {
            return inFunction(ctx, classContainer, methodName(ctx.methodDefinition()),
                    ctx.methodDefinition().formalParameterList(), ctx.methodDefinition().functionBody());
        }
        if (ctx.fieldDefinition() != null) {
            return field(ctx.fieldDefinition());
        }
        return ctx.block() == null ? null : discarded("static", ctx.block());
    }

    private static String methodName(JavaScriptParser.MethodDefinitionContext ctx) {
        if (ctx.getter() != null) {
            return GET + plain(ctx.getter().classElementName().getText());
        }
        if (ctx.setter() != null) {
            return SET + plain(ctx.setter().classElementName().getText());
        }
        return plain(ctx.classElementName().getText());
    }

    private Void field(JavaScriptParser.FieldDefinitionContext ctx) {
        if (ctx.initializer() == null) {
            return null;
        }
        final String name = plain(ctx.classElementName().getText());
        final Frame outer = frame;
        frame = new Frame(classContainer, name);
        named(name, true, ctx.initializer().singleExpression());
        frame = outer;
        return null;
    }

    private Void discarded(String name, ParseTree tree) {
        final Frame outer = frame;
        frame = new Frame(classContainer, name);
        visit(tree);
        frame = outer;
        return null;
    }

    private Void named(String simple, boolean member, JavaScriptParser.SingleExpressionContext value) {
        if (isUnnamedFunctionOrClass(value)) {
            assigned = new Assigned(simple, member);
        }
        visit(value);
        assigned = null;
        return null;
    }

    private static boolean isUnnamedFunctionOrClass(JavaScriptParser.SingleExpressionContext value) {
        if (value instanceof JavaScriptParser.FunctionExpressionContext function) {
            return !(function.anonymousFunction() instanceof JavaScriptParser.NamedFunctionContext);
        }
        return value instanceof JavaScriptParser.ClassExpressionContext type && type.identifier() == null;
    }

    private Void inClass(String simple, ParserRuleContext ctx) {
        final String outer = classContainer;
        classContainer = path + "#" + simple;
        visitChildren(ctx);
        classContainer = outer;
        return null;
    }

    private Void inUnnamedFunction(ParserRuleContext ctx, String kind, ParseTree parameters, ParseTree body) {
        final Assigned name = assigned;
        assigned = null;
        if (name == null) {
            return inFunction(ctx, frame.container, frame.name + kind + "@" + ctx.getStart().getLine(), parameters,
                    body);
        }
        return name.member ? inFunction(ctx, classContainer, name.simple, parameters, body)
                : inFunction(ctx, frame.container, chained(name.simple), parameters, body);
    }

    private Void inFunction(ParserRuleContext whole, String container, String name, ParseTree parameters,
            ParseTree body) {
        final Frame outer = frame;
        if (parameters != null) {
            frame = new Frame(container, name);
            visit(parameters);
        }
        frame = new Frame(container, name);
        visit(body);
        found.add(new SourceFunction(container, name, display(container, name), position(whole.getStart()),
                position(whole.getStop()), frame.complexity, path));
        frame = outer;
        return null;
    }

    private String display(String container, String name) {
        return container + (container.equals(path) ? "#" : ".") + name;
    }

    private String chained(String name) {
        return frame.name.isEmpty() ? name : frame.name + "." + name;
    }

    private static String plain(String text) {
        final boolean quoted = text.length() > 1 && (text.charAt(0) == '\'' || text.charAt(0) == '"');
        return quoted ? text.substring(1, text.length() - 1) : text;
    }

    private static Position position(Token token) {
        return new Position(token.getLine(), token.getCharPositionInLine() + 1);
    }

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
