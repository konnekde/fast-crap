package tech.konnek.fastcrap.modules.scoring.internal.typescript;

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

final class FunctionCollector extends TypeScriptParserBaseVisitor<Void> {

    private static final Set<String> LOGICAL_ASSIGNMENTS = Set.of("&&=", "||=", "??=");

    private static final String GET = "get ";

    private static final String SET = "set ";

    private final List<SourceFunction> found = new ArrayList<>();

    private final String path;

    private Frame frame;

    private String classContainer;

    private String namespace = "";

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
    public Void visitFunctionDeclaration(TypeScriptParser.FunctionDeclarationContext ctx) {
        return ctx.functionBody() == null ? null : inFunction(ctx, frame.container,
                chained(ctx.identifier().getText()), ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitAnonymousFunctionDecl(TypeScriptParser.AnonymousFunctionDeclContext ctx) {
        return inUnnamedFunction(ctx, "$function", ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitArrowFunction(TypeScriptParser.ArrowFunctionContext ctx) {
        return inUnnamedFunction(ctx, "$arrow", ctx.arrowFunctionParameters(), ctx.arrowFunctionBody());
    }

    @Override
    public Void visitVariableDeclaration(TypeScriptParser.VariableDeclarationContext ctx) {
        final TypeScriptParser.IdentifierContext name = ctx.assignable().identifier();
        return name == null || ctx.singleExpression() == null ? visitChildren(ctx)
                : named(name.getText(), false, ctx.singleExpression());
    }

    @Override
    public Void visitAssignmentExpression(TypeScriptParser.AssignmentExpressionContext ctx) {
        return ctx.singleExpression(0) instanceof TypeScriptParser.IdentifierExpressionContext name
                ? named(name.getText(), false, ctx.singleExpression(1)) : visitChildren(ctx);
    }

    @Override
    public Void visitPropertyExpressionAssignment(TypeScriptParser.PropertyExpressionAssignmentContext ctx) {
        return named(plain(ctx.propertyName().getText()), false, ctx.singleExpression());
    }

    @Override
    public Void visitPropertyGetter(TypeScriptParser.PropertyGetterContext ctx) {
        return inFunction(ctx, frame.container, chained(GET + plain(ctx.getter().classElementName().getText())),
                null, ctx.functionBody());
    }

    @Override
    public Void visitPropertySetter(TypeScriptParser.PropertySetterContext ctx) {
        return inFunction(ctx, frame.container, chained(SET + plain(ctx.setter().classElementName().getText())),
                ctx.formalParameterArg(), ctx.functionBody());
    }

    @Override
    public Void visitExportDefaultDeclaration(TypeScriptParser.ExportDefaultDeclarationContext ctx) {
        return named("default", false, ctx.singleExpression());
    }

    @Override
    public Void visitIfStatement(TypeScriptParser.IfStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitDoStatement(TypeScriptParser.DoStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitWhileStatement(TypeScriptParser.WhileStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitForStatement(TypeScriptParser.ForStatementContext ctx) {
        return hasCondition(ctx) ? counted(ctx) : visitChildren(ctx);
    }

    @Override
    public Void visitForInStatement(TypeScriptParser.ForInStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitForOfStatement(TypeScriptParser.ForOfStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitLogicalAndExpression(TypeScriptParser.LogicalAndExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitLogicalOrExpression(TypeScriptParser.LogicalOrExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitTernaryExpression(TypeScriptParser.TernaryExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitCoalesceExpression(TypeScriptParser.CoalesceExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitMemberDotExpression(TypeScriptParser.MemberDotExpressionContext ctx) {
        return ctx.QuestionMarkDot() == null ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitMemberIndexExpression(TypeScriptParser.MemberIndexExpressionContext ctx) {
        return ctx.QuestionMarkDot() == null ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitArgumentsExpression(TypeScriptParser.ArgumentsExpressionContext ctx) {
        return ctx.QuestionMarkDot() == null ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitCaseBlock(TypeScriptParser.CaseBlockContext ctx) {
        frame.complexity += caseTargets(ctx);
        return visitChildren(ctx);
    }

    private static boolean hasCondition(TypeScriptParser.ForStatementContext ctx) {
        return ctx.getChild(ctx.children.indexOf(ctx.SemiColon(0)) + 1)
                instanceof TypeScriptParser.ExpressionSequenceContext;
    }

    private static int caseTargets(TypeScriptParser.CaseBlockContext ctx) {
        int targets = 0;
        boolean pending = false;
        for (ParserRuleContext clause : clauses(ctx)) {
            pending |= clause instanceof TypeScriptParser.CaseClauseContext;
            if (clause.getRuleContext(TypeScriptParser.StatementListContext.class, 0) != null) {
                targets += pending ? 1 : 0;
                pending = false;
            }
        }
        return pending ? targets + 1 : targets;
    }

    private static List<ParserRuleContext> clauses(TypeScriptParser.CaseBlockContext ctx) {
        return ctx.children.stream().flatMap(child -> child instanceof TypeScriptParser.CaseClausesContext group
                ? group.caseClause().stream().map(ParserRuleContext.class::cast) : Stream.of(child))
                .filter(ParserRuleContext.class::isInstance).map(ParserRuleContext.class::cast).toList();
    }

    @Override
    public Void visitAssignmentOperatorExpression(TypeScriptParser.AssignmentOperatorExpressionContext ctx) {
        return LOGICAL_ASSIGNMENTS.contains(ctx.assignmentOperator().getText()) ? counted(ctx) : visitChildren(ctx);
    }

    private Void counted(ParserRuleContext ctx) {
        frame.complexity++;
        return visitChildren(ctx);
    }

    @Override
    public Void visitFunctionProperty(TypeScriptParser.FunctionPropertyContext ctx) {
        return inFunction(ctx, frame.container, chained(plain(ctx.propertyName().getText())),
                ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitNamespaceDeclaration(TypeScriptParser.NamespaceDeclarationContext ctx) {
        if (ctx.identifier() == null) {
            return visitChildren(ctx);
        }
        final Frame outerFrame = frame;
        final String outerNamespace = namespace;
        final String outerClass = classContainer;
        namespace += ctx.identifier().getText()
                + ctx.identifierName().stream().map(name -> "." + name.getText()).reduce("", String::concat) + ".";
        frame = new Frame(path + "#" + namespace.substring(0, namespace.length() - 1), "");
        classContainer = frame.container;
        visitChildren(ctx);
        frame = outerFrame;
        namespace = outerNamespace;
        classContainer = outerClass;
        return null;
    }

    @Override
    public Void visitDecorator(TypeScriptParser.DecoratorContext ctx) {
        final Frame outer = frame;
        frame = new Frame(classContainer, "");
        visitChildren(ctx);
        frame = outer;
        return null;
    }

    @Override
    public Void visitClassDeclaration(TypeScriptParser.ClassDeclarationContext ctx) {
        return inClass(ctx.identifier().getText(), ctx);
    }

    @Override
    public Void visitClassExpression(TypeScriptParser.ClassExpressionContext ctx) {
        final Assigned name = assigned;
        assigned = null;
        if (ctx.identifier() != null) {
            return inClass(ctx.identifier().getText(), ctx);
        }
        return inClass(name == null ? "$class@" + ctx.getStart().getLine() : name.simple, ctx);
    }

    private Void inClass(String simple, ParserRuleContext ctx) {
        final String outer = classContainer;
        classContainer = path + "#" + namespace + simple;
        visitChildren(ctx);
        classContainer = outer;
        return null;
    }

    @Override
    public Void visitClassMember(TypeScriptParser.ClassMemberContext ctx) {
        final TypeScriptParser.MethodDefinitionContext method = ctx.methodDefinition();
        if (method != null) {
            return method.functionBody() == null ? null
                    : inFunction(ctx, classContainer, methodName(method), method.formalParameterList(),
                            method.functionBody());
        }
        return ctx.fieldDefinition() == null ? null : field(ctx.fieldDefinition());
    }

    private Void field(TypeScriptParser.FieldDefinitionContext ctx) {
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

    private static String methodName(TypeScriptParser.MethodDefinitionContext ctx) {
        if (ctx.getter() != null) {
            return GET + plain(ctx.getter().classElementName().getText());
        }
        if (ctx.setter() != null) {
            return SET + plain(ctx.setter().classElementName().getText());
        }
        return plain(ctx.classElementName().getText());
    }

    private Void named(String simple, boolean member, TypeScriptParser.SingleExpressionContext value) {
        if (isUnnamedFunctionOrClass(unwrapped(value))) {
            assigned = new Assigned(simple, member);
        }
        visit(value);
        assigned = null;
        return null;
    }

    private static TypeScriptParser.SingleExpressionContext unwrapped(TypeScriptParser.SingleExpressionContext value) {
        return switch (value) {
            case TypeScriptParser.AsExpressionContext as -> unwrapped(as.singleExpression());
            case TypeScriptParser.SatisfiesExpressionContext satisfies -> unwrapped(satisfies.singleExpression());
            case TypeScriptParser.NonNullExpressionContext nonNull -> unwrapped(nonNull.singleExpression());
            case TypeScriptParser.ParenthesizedExpressionContext parenthesized
                    when parenthesized.expressionSequence().singleExpression().size() == 1 ->
                    unwrapped(parenthesized.expressionSequence().singleExpression(0));
            default -> value;
        };
    }

    private static boolean isUnnamedFunctionOrClass(TypeScriptParser.SingleExpressionContext value) {
        if (value instanceof TypeScriptParser.FunctionExpressionContext function) {
            return !(function.anonymousFunction() instanceof TypeScriptParser.NamedFunctionContext);
        }
        return value instanceof TypeScriptParser.ClassExpressionContext type && type.identifier() == null;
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
