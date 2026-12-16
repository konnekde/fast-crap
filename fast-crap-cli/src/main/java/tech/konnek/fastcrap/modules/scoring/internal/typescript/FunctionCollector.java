package tech.konnek.fastcrap.modules.scoring.internal.typescript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import org.antlr.v4.runtime.ParserRuleContext;

import java.util.List;
import java.util.stream.Stream;

import static tech.konnek.fastcrap.modules.scoring.internal.FunctionScopes.*;

final class FunctionCollector extends TypeScriptParserBaseVisitor<Void> {

    private final FunctionScopes scopes;

    private String namespace = "";

    FunctionCollector(String path) {
        super();
        this.scopes = new FunctionScopes(path, this::visit);
    }

    List<SourceFunction> functions() {
        return scopes.functions();
    }

    @Override
    public Void visitFunctionDeclaration(TypeScriptParser.FunctionDeclarationContext ctx) {
        return ctx.functionBody() == null ? null : scopes.inFunction(ctx, scopes.container(),
                scopes.chained(ctx.identifier().getText()), ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitAnonymousFunctionDecl(TypeScriptParser.AnonymousFunctionDeclContext ctx) {
        return scopes.inUnnamedFunction(ctx, FUNCTION, ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitArrowFunction(TypeScriptParser.ArrowFunctionContext ctx) {
        return scopes.inUnnamedFunction(ctx, ARROW, ctx.arrowFunctionParameters(), ctx.arrowFunctionBody());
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
        return scopes.inFunction(ctx, scopes.container(),
                scopes.chained(GET_PREFIX + plain(ctx.getter().classElementName().getText())), null,
                ctx.functionBody());
    }

    @Override
    public Void visitPropertySetter(TypeScriptParser.PropertySetterContext ctx) {
        return scopes.inFunction(ctx, scopes.container(),
                scopes.chained(SET_PREFIX + plain(ctx.setter().classElementName().getText())), ctx.formalParameterArg(),
                ctx.functionBody());
    }

    @Override
    public Void visitExportDefaultDeclaration(TypeScriptParser.ExportDefaultDeclarationContext ctx) {
        return named(DEFAULT_EXPORT, false, ctx.singleExpression());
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
        scopes.count(caseTargets(ctx));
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
        scopes.count();
        return visitChildren(ctx);
    }

    @Override
    public Void visitFunctionProperty(TypeScriptParser.FunctionPropertyContext ctx) {
        return scopes.inFunction(ctx, scopes.container(), scopes.chained(plain(ctx.propertyName().getText())),
                ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitNamespaceDeclaration(TypeScriptParser.NamespaceDeclarationContext ctx) {
        if (ctx.identifier() == null) {
            return visitChildren(ctx);
        }
        final String outerNamespace = namespace;
        namespace += ctx.identifier().getText()
                + ctx.identifierName().stream().map(name -> "." + name.getText()).reduce("", String::concat) + ".";
        final String container = scopes.under(namespace.substring(0, namespace.length() - 1));
        scopes.inFrame(container, "", () -> scopes.inClass(container, () -> visitChildren(ctx)));
        namespace = outerNamespace;
        return null;
    }

    @Override
    public Void visitDecorator(TypeScriptParser.DecoratorContext ctx) {
        scopes.inFrame(scopes.classContainer(), "", () -> visitChildren(ctx));
        return null;
    }

    @Override
    public Void visitClassDeclaration(TypeScriptParser.ClassDeclarationContext ctx) {
        return inClass(ctx.identifier().getText(), ctx);
    }

    @Override
    public Void visitClassExpression(TypeScriptParser.ClassExpressionContext ctx) {
        return inClass(scopes.classSimple(ctx.identifier(), ctx), ctx);
    }

    private Void inClass(String simple, ParserRuleContext ctx) {
        scopes.inClass(scopes.under(namespace + simple), () -> visitChildren(ctx));
        return null;
    }

    @Override
    public Void visitClassMember(TypeScriptParser.ClassMemberContext ctx) {
        final TypeScriptParser.MethodDefinitionContext method = ctx.methodDefinition();
        if (method != null) {
            return method.functionBody() == null ? null
                    : scopes.inFunction(ctx, scopes.classContainer(), methodName(method),
                            method.formalParameterList(), method.functionBody());
        }
        if (ctx.block() != null) {
            return scopes.inStaticBlock(ctx.block());
        }
        return ctx.fieldDefinition() == null ? null : field(ctx.fieldDefinition());
    }

    private Void field(TypeScriptParser.FieldDefinitionContext ctx) {
        if (ctx.initializer() == null) {
            return null;
        }
        final String name = plain(ctx.classElementName().getText());
        scopes.inFrame(scopes.classContainer(), name,
                () -> named(name, true, ctx.initializer().singleExpression()));
        return null;
    }

    private static String methodName(TypeScriptParser.MethodDefinitionContext ctx) {
        if (ctx.getter() != null) {
            return GET_PREFIX + plain(ctx.getter().classElementName().getText());
        }
        if (ctx.setter() != null) {
            return SET_PREFIX + plain(ctx.setter().classElementName().getText());
        }
        return plain(ctx.classElementName().getText());
    }

    private Void named(String simple, boolean member, TypeScriptParser.SingleExpressionContext value) {
        scopes.named(simple, member, isUnnamedFunctionOrClass(unwrapped(value)), value);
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
}
