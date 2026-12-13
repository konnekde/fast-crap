package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import org.antlr.v4.runtime.CharStream;

import java.util.Set;

/**
 * The JavaScript lexer's token types, handed to {@link ScriptLexerBase}: which tokens end an operand, so that a
 * slash or a {@code <} after one is no regular expression and no tag, and which access a member.
 */
public abstract class JavaScriptLexerBase extends ScriptLexerBase {

    private static final Set<Integer> ENDS_OPERAND = Set.of(JavaScriptLexer.Identifier, JavaScriptLexer.NullLiteral,
            JavaScriptLexer.BooleanLiteral, JavaScriptLexer.This, JavaScriptLexer.CloseBracket,
            JavaScriptLexer.CloseParen, JavaScriptLexer.OctalIntegerLiteral, JavaScriptLexer.DecimalLiteral,
            JavaScriptLexer.HexIntegerLiteral, JavaScriptLexer.OctalIntegerLiteral2,
            JavaScriptLexer.BinaryIntegerLiteral, JavaScriptLexer.BigHexIntegerLiteral,
            JavaScriptLexer.BigOctalIntegerLiteral, JavaScriptLexer.BigBinaryIntegerLiteral,
            JavaScriptLexer.BigDecimalIntegerLiteral, JavaScriptLexer.StringLiteral, JavaScriptLexer.BackTick,
            JavaScriptLexer.From, JavaScriptLexer.Of, JavaScriptLexer.As, JavaScriptLexer.Async,
            JavaScriptLexer.NonStrictLet, JavaScriptLexer.PlusPlus, JavaScriptLexer.MinusMinus,
            JavaScriptLexer.JsxClose, JavaScriptLexer.JsxSelfClose);

    private static final Set<Integer> MEMBER_ACCESS = Set.of(JavaScriptLexer.Dot, JavaScriptLexer.QuestionMarkDot);

    public JavaScriptLexerBase(CharStream input) {
        super(input, new LexerTokens(ENDS_OPERAND, MEMBER_ACCESS, JavaScriptLexer.OpenBrace,
                JavaScriptLexer.JSX_TEXT));
    }
}
