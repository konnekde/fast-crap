package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import org.antlr.v4.runtime.ParserRuleContext;

import java.util.List;
import java.util.stream.Stream;

import static tech.konnek.fastcrap.modules.scoring.internal.FunctionScopes.*;

final class FunctionCollector extends JavaScriptParserBaseVisitor<Void> {

    private final FunctionScopes scopes;

    FunctionCollector(String path) {
        super();
        this.scopes = new FunctionScopes(path, this::visit);
    }

    List<SourceFunction> functions() {
        return scopes.functions();
    }

    @Override
    public Void visitFunctionDeclaration(JavaScriptParser.FunctionDeclarationContext ctx) {
        return scopes.inFunction(ctx, scopes.container(), scopes.chained(ctx.identifier().getText()),
                ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitAnonymousFunctionDecl(JavaScriptParser.AnonymousFunctionDeclContext ctx) {
        return scopes.inUnnamedFunction(ctx, FUNCTION, ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitArrowFunction(JavaScriptParser.ArrowFunctionContext ctx) {
        return scopes.inUnnamedFunction(ctx, ARROW, ctx.arrowFunctionParameters(), ctx.arrowFunctionBody());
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
        return named(DEFAULT_EXPORT, false, ctx.singleExpression());
    }

    @Override
    public Void visitFunctionProperty(JavaScriptParser.FunctionPropertyContext ctx) {
        return scopes.inFunction(ctx, scopes.container(), scopes.chained(plain(ctx.propertyName().getText())),
                ctx.formalParameterList(), ctx.functionBody());
    }

    @Override
    public Void visitPropertyGetter(JavaScriptParser.PropertyGetterContext ctx) {
        return scopes.inFunction(ctx, scopes.container(),
                scopes.chained(GET_PREFIX + plain(ctx.getter().classElementName().getText())), null,
                ctx.functionBody());
    }

    @Override
    public Void visitPropertySetter(JavaScriptParser.PropertySetterContext ctx) {
        return scopes.inFunction(ctx, scopes.container(),
                scopes.chained(SET_PREFIX + plain(ctx.setter().classElementName().getText())), ctx.formalParameterArg(),
                ctx.functionBody());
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
        scopes.count(caseTargets(ctx));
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
        scopes.count();
        return visitChildren(ctx);
    }

    @Override
    public Void visitClassDeclaration(JavaScriptParser.ClassDeclarationContext ctx) {
        return inClass(ctx.identifier().getText(), ctx);
    }

    @Override
    public Void visitClassExpression(JavaScriptParser.ClassExpressionContext ctx) {
        return inClass(scopes.classSimple(ctx.identifier(), ctx), ctx);
    }

    @Override
    public Void visitClassElement(JavaScriptParser.ClassElementContext ctx) {
        if (ctx.methodDefinition() != null) {
            return scopes.inFunction(ctx, scopes.classContainer(), methodName(ctx.methodDefinition()),
                    ctx.methodDefinition().formalParameterList(), ctx.methodDefinition().functionBody());
        }
        if (ctx.fieldDefinition() != null) {
            return field(ctx.fieldDefinition());
        }
        return ctx.block() == null ? null : scopes.inStaticBlock(ctx.block());
    }

    private static String methodName(JavaScriptParser.MethodDefinitionContext ctx) {
        if (ctx.getter() != null) {
            return GET_PREFIX + plain(ctx.getter().classElementName().getText());
        }
        if (ctx.setter() != null) {
            return SET_PREFIX + plain(ctx.setter().classElementName().getText());
        }
        return plain(ctx.classElementName().getText());
    }

    private Void field(JavaScriptParser.FieldDefinitionContext ctx) {
        if (ctx.initializer() == null) {
            return null;
        }
        final String name = plain(ctx.classElementName().getText());
        scopes.inFrame(scopes.classContainer(), name,
                () -> named(name, true, ctx.initializer().singleExpression()));
        return null;
    }

    private Void named(String simple, boolean member, JavaScriptParser.SingleExpressionContext value) {
        scopes.named(simple, member, isUnnamedFunctionOrClass(value), value);
        return null;
    }

    private static boolean isUnnamedFunctionOrClass(JavaScriptParser.SingleExpressionContext value) {
        if (value instanceof JavaScriptParser.FunctionExpressionContext function) {
            return !(function.anonymousFunction() instanceof JavaScriptParser.NamedFunctionContext);
        }
        return value instanceof JavaScriptParser.ClassExpressionContext type && type.identifier() == null;
    }

    private Void inClass(String simple, ParserRuleContext ctx) {
        scopes.inClass(scopes.under(simple), () -> visitChildren(ctx));
        return null;
    }
}
