package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Token;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;

/**
 * The lexer methods the JavaScript grammar calls from its actions and predicates: whether a slash starts a regular
 * expression, whether the code is strict, and which brace closes a template expression.
 */
public abstract class JavaScriptLexerBase extends Lexer {

    private static final Set<Integer> ENDS_OPERAND = Set.of(JavaScriptLexer.Identifier, JavaScriptLexer.NullLiteral,
            JavaScriptLexer.BooleanLiteral, JavaScriptLexer.This, JavaScriptLexer.CloseBracket,
            JavaScriptLexer.CloseParen, JavaScriptLexer.OctalIntegerLiteral, JavaScriptLexer.DecimalLiteral,
            JavaScriptLexer.HexIntegerLiteral, JavaScriptLexer.StringLiteral, JavaScriptLexer.PlusPlus,
            JavaScriptLexer.MinusMinus);

    private static final Set<String> DIRECTIVES = Set.of("\"use strict\"", "'use strict'");

    private final Deque<Boolean> scopeStrictModes = new ArrayDeque<>();

    private final Deque<Integer> templateDepthStack = new ArrayDeque<>();

    private Token lastToken;

    private boolean useStrictCurrent;

    private int currentDepth;

    public JavaScriptLexerBase(CharStream input) {
        super(input);
    }

    protected boolean isStartOfFile() {
        return lastToken == null;
    }

    protected boolean isStrictMode() {
        return useStrictCurrent;
    }

    protected boolean isInTemplateString() {
        return !templateDepthStack.isEmpty() && templateDepthStack.peek() == currentDepth;
    }

    @Override
    public Token nextToken() {
        final Token next = super.nextToken();
        if (next.getChannel() == Token.DEFAULT_CHANNEL) {
            lastToken = next;
        }
        return next;
    }

    protected void processOpenBrace() {
        currentDepth++;
        useStrictCurrent = !scopeStrictModes.isEmpty() && scopeStrictModes.peek();
        scopeStrictModes.push(useStrictCurrent);
    }

    protected void processCloseBrace() {
        final Boolean closed = scopeStrictModes.poll();
        useStrictCurrent = closed != null && closed;
        currentDepth--;
    }

    protected void processTemplateOpenBrace() {
        currentDepth++;
        templateDepthStack.push(currentDepth);
    }

    protected void processTemplateCloseBrace() {
        templateDepthStack.pop();
        currentDepth--;
    }

    protected void processStringLiteral() {
        if (startsScope() && DIRECTIVES.contains(getText())) {
            scopeStrictModes.poll();
            useStrictCurrent = true;
            scopeStrictModes.push(true);
        }
    }

    private boolean startsScope() {
        return lastToken == null || lastToken.getType() == JavaScriptLexer.OpenBrace;
    }

    protected boolean isRegexPossible() {
        return lastToken == null || !ENDS_OPERAND.contains(lastToken.getType());
    }
}
