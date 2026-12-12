package tech.konnek.fastcrap.modules.scoring.internal.typescript;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Token;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;

/**
 * The lexer methods the TypeScript grammar calls from its actions and predicates: whether a slash starts a regular
 * expression, whether the code is strict, and which brace closes a template expression.
 */
public abstract class TypeScriptLexerBase extends Lexer {

    private static final Set<Integer> ENDS_OPERAND = Set.of(TypeScriptLexer.Identifier, TypeScriptLexer.NullLiteral,
            TypeScriptLexer.BooleanLiteral, TypeScriptLexer.This, TypeScriptLexer.CloseBracket,
            TypeScriptLexer.CloseParen, TypeScriptLexer.OctalIntegerLiteral, TypeScriptLexer.DecimalLiteral,
            TypeScriptLexer.HexIntegerLiteral, TypeScriptLexer.StringLiteral, TypeScriptLexer.PlusPlus,
            TypeScriptLexer.MinusMinus);

    private static final Set<Integer> MEMBER_ACCESS = Set.of(TypeScriptLexer.Dot, TypeScriptLexer.QuestionMarkDot);

    private static final Set<String> DIRECTIVES = Set.of("\"use strict\"", "'use strict'");

    private final Deque<Boolean> scopeStrictModes = new ArrayDeque<>();

    private final Deque<Integer> templateDepthStack = new ArrayDeque<>();

    private Token lastToken;

    private Token beforeLastToken;

    private boolean useStrictCurrent;

    private int currentDepth;

    public TypeScriptLexerBase(CharStream input) {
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
            beforeLastToken = lastToken;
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
        return lastToken == null || lastToken.getType() == TypeScriptLexer.OpenBrace;
    }

    protected boolean isRegexPossible() {
        return lastToken == null
                || !(isOneOf(lastToken, ENDS_OPERAND) || isPostfixNot(lastToken)
                || isOneOf(beforeLastToken, MEMBER_ACCESS));
    }

    private boolean isPostfixNot(Token last) {
        return last.getType() == TypeScriptLexer.Not && isOneOf(beforeLastToken, ENDS_OPERAND);
    }

    private static boolean isOneOf(Token token, Set<Integer> types) {
        return token != null && types.contains(token.getType());
    }
}
