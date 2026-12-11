package tech.konnek.fastcrap.modules.scoring.internal.php;

import tech.konnek.fastcrap.modules.scoring.internal.Position;
import tech.konnek.fastcrap.modules.scoring.internal.SourceFunction;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

final class FunctionCollector extends PhpParserBaseVisitor<Void> {

    private final List<SourceFunction> found = new ArrayList<>();

    private final Frame fileLevel;

    private Frame frame;

    private String namespace = "";

    private String classContainer = "";

    FunctionCollector(String path) {
        super();
        fileLevel = new Frame(path, "", path);
        frame = fileLevel;
    }

    List<SourceFunction> functions() {
        final Map<String, Long> sharing = found.stream()
                .collect(Collectors.groupingBy(SourceFunction::displayName, Collectors.counting()));
        return found.stream().map(function -> sharing.get(function.displayName()) > 1
                ? withColumn(function) : function).toList();
    }

    private static SourceFunction withColumn(SourceFunction function) {
        final String column = ":" + function.start().column();
        return new SourceFunction(function.container(), function.name() + column,
                function.displayName() + column, function.start(), function.end(), function.complexity());
    }

    @Override
    public Void visitNamespaceDeclaration(PhpParser.NamespaceDeclarationContext ctx) {
        namespace = ctx.namespaceNameList().getText();
        return visitChildren(ctx);
    }

    @Override
    public Void visitClassDeclaration(PhpParser.ClassDeclarationContext ctx) {
        return inClass(qualified(ctx.identifier().getText()), ctx);
    }

    @Override
    public Void visitAnonymousClass(PhpParser.AnonymousClassContext ctx) {
        return inClass(frame.display + "$class@" + ctx.getStart().getLine(), ctx);
    }

    @Override
    public Void visitClassStatement(PhpParser.ClassStatementContext ctx) {
        if (ctx.Function_() == null || ctx.methodBody().blockStatement() == null) {
            return null;
        }
        final String name = ctx.identifier().getText();
        return inFunction(ctx, classContainer, name, classContainer + "::" + name, ctx.methodBody().blockStatement());
    }

    @Override
    public Void visitFunctionDeclaration(PhpParser.FunctionDeclarationContext ctx) {
        final String name = ctx.identifier().getText();
        return inFunction(ctx, namespace, name, qualified(name), ctx.blockStatement());
    }

    @Override
    public Void visitLambdaFunctionExpr(PhpParser.LambdaFunctionExprContext ctx) {
        final boolean arrow = ctx.LambdaFn() != null;
        final String suffix = (arrow ? "$arrow@" : "$closure@") + ctx.getStart().getLine();
        return inFunction(ctx, frame.container, frame.name + suffix, frame.display + suffix,
                arrow ? ctx.expression() : ctx.blockStatement());
    }

    @Override
    public Void visitIfStatement(PhpParser.IfStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitElseIfStatement(PhpParser.ElseIfStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitElseIfColonStatement(PhpParser.ElseIfColonStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitWhileStatement(PhpParser.WhileStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitDoWhileStatement(PhpParser.DoWhileStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitForStatement(PhpParser.ForStatementContext ctx) {
        return ctx.expressionList() == null ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitForeachStatement(PhpParser.ForeachStatementContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitLogicalAndExpression(PhpParser.LogicalAndExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitLogicalIncOrExpression(PhpParser.LogicalIncOrExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitConditionalExpression(PhpParser.ConditionalExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitCoalesceExpression(PhpParser.CoalesceExpressionContext ctx) {
        return counted(ctx);
    }

    @Override
    public Void visitAssignmentExpression(PhpParser.AssignmentExpressionContext ctx) {
        final boolean coalescing = ctx.assignmentOperator() != null
                && "??=".equals(ctx.assignmentOperator().getText());
        return coalescing ? counted(ctx) : visitChildren(ctx);
    }

    @Override
    public Void visitMemberAccess(PhpParser.MemberAccessContext ctx) {
        return ctx.NullSafeObjectOperator() == null ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitSwitchBlock(PhpParser.SwitchBlockContext ctx) {
        return ctx.Case().isEmpty() ? visitChildren(ctx) : counted(ctx);
    }

    @Override
    public Void visitMatchItem(PhpParser.MatchItemContext ctx) {
        final boolean fallback = ctx.expression().size() == 2 && "default".equalsIgnoreCase(
                ctx.expression(0).getText());
        return fallback ? visitChildren(ctx) : counted(ctx);
    }

    private Void counted(ParserRuleContext ctx) {
        frame.complexity++;
        return visitChildren(ctx);
    }

    private Void inClass(String container, ParserRuleContext ctx) {
        final String outer = classContainer;
        classContainer = container;
        visitChildren(ctx);
        classContainer = outer;
        return null;
    }

    private Void inFunction(ParserRuleContext whole, String container, String name, String displayName,
                            ParseTree body) {
        final Frame outer = frame;
        frame = new Frame(container, name, displayName);
        visit(body);
        found.add(new SourceFunction(container, name, displayName, position(whole.getStart()),
                position(whole.getStop()), frame.complexity));
        frame = outer;
        return null;
    }

    private String qualified(String name) {
        return namespace.isEmpty() ? name : namespace + "\\" + name;
    }

    private static Position position(Token token) {
        return new Position(token.getLine(), token.getCharPositionInLine() + 1);
    }

    private static final class Frame {

        private final String container;

        private final String name;

        private final String display;

        private int complexity = 1;

        Frame(String container, String name, String display) {
            this.container = container;
            this.name = name;
            this.display = display;
        }
    }
}
