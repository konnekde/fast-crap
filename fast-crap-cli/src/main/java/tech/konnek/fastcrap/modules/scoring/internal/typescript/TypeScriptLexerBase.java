package tech.konnek.fastcrap.modules.scoring.internal.typescript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import org.antlr.v4.runtime.*;

import java.util.Set;

/**
 * The TypeScript lexer's token types, handed to {@link ScriptLexerBase}, and what only a TypeScript lexer decides:
 * whether a {@code <} in a .tsx file opens a JSX tag or type parameters, a type or type arguments.
 */
public abstract class TypeScriptLexerBase extends ScriptLexerBase {

    private static final Set<Integer> ENDS_OPERAND = Set.of(TypeScriptLexer.Identifier, TypeScriptLexer.NullLiteral,
            TypeScriptLexer.BooleanLiteral, TypeScriptLexer.This, TypeScriptLexer.CloseBracket,
            TypeScriptLexer.CloseParen, TypeScriptLexer.OctalIntegerLiteral, TypeScriptLexer.DecimalLiteral,
            TypeScriptLexer.HexIntegerLiteral, TypeScriptLexer.OctalIntegerLiteral2,
            TypeScriptLexer.BinaryIntegerLiteral, TypeScriptLexer.BigHexIntegerLiteral,
            TypeScriptLexer.BigOctalIntegerLiteral, TypeScriptLexer.BigBinaryIntegerLiteral,
            TypeScriptLexer.BigDecimalIntegerLiteral, TypeScriptLexer.StringLiteral, TypeScriptLexer.BackTick,
            TypeScriptLexer.From, TypeScriptLexer.Of, TypeScriptLexer.PlusPlus, TypeScriptLexer.MinusMinus,
            TypeScriptLexer.JsxClose, TypeScriptLexer.JsxSelfClose);

    private static final Set<Integer> MEMBER_ACCESS = Set.of(TypeScriptLexer.Dot, TypeScriptLexer.QuestionMarkDot);

    private static final Set<Integer> TYPE_KEYWORDS = Set.of(TypeScriptLexer.As, TypeScriptLexer.Satisfies,
            TypeScriptLexer.Function_, TypeScriptLexer.New);

    private static final Set<Integer> TYPE_LEADS = Set.of(TypeScriptLexer.Colon, TypeScriptLexer.ARROW,
            TypeScriptLexer.OpenParen, TypeScriptLexer.OpenBracket, TypeScriptLexer.Comma,
            TypeScriptLexer.QuestionMark, TypeScriptLexer.Extends, TypeScriptLexer.LessThan);

    private static final Set<Integer> MEMBER_LEADS = Set.of(TypeScriptLexer.OpenBrace, TypeScriptLexer.SemiColon,
            TypeScriptLexer.Comma);

    private static final Set<Integer> LIST_STARTS = Set.of(TypeScriptLexer.LessThan, TypeScriptLexer.Comma);

    private static final String SIGNATURE_ENDS = ":;,}";

    private static final String EXTENDS_ATTRIBUTE_ENDS = "=>/";

    private static final String CONST = "const";

    private static final String EXTENDS = "extends";

    private Token thirdLastToken;

    private boolean jsx;

    public TypeScriptLexerBase(CharStream input) {
        super(input, new LexerTokens(ENDS_OPERAND, MEMBER_ACCESS, TypeScriptLexer.OpenBrace,
                TypeScriptLexer.JSX_TEXT));
    }

    @Override
    public Token nextToken() {
        final Token beforeLast = beforeLastToken();
        final Token next = super.nextToken();
        if (next.getChannel() == Token.DEFAULT_CHANNEL) {
            thirdLastToken = beforeLast;
        }
        return next;
    }

    @Override
    protected boolean isRegexPossible() {
        return super.isRegexPossible() && !isPostfixNot(lastToken());
    }

    /** Makes this lexer read a {@code <} where an expression starts as the start of a JSX tag, as in a .tsx file. */
    public TypeScriptLexerBase withJsx() {
        jsx = true;
        return this;
    }

    @Override
    protected boolean isJsxTagPossible() {
        return jsx && isRegexPossible() && !typeParametersAhead() && !isTypePosition();
    }

    /** Whether the {@code <<} just read is two {@code <}: type arguments opened by a generic function type. */
    protected boolean opensTypeArguments() {
        return endsOperand(lastToken()) && genericFunctionTypeAhead();
    }

    /**
     * Whether the tokens before the {@code <} leave room for type parameters or a type only: after {@code as} or
     * {@code new}, where a type is written, or where a generic function type or a signature follows.
     */
    private boolean isTypePosition() {
        final int last = lastType();
        if (TYPE_KEYWORDS.contains(last)) {
            return true;
        }
        return switch (last) {
            case TypeScriptLexer.Assign -> typeFollowsEquals();
            default -> functionTypeOrSignatureAhead(last);
        };
    }

    private int lastType() {
        return typeOf(lastToken());
    }

    private static int typeOf(Token token) {
        return token == null ? -1 : token.getType();
    }

    private boolean typeFollowsEquals() {
        return endsTypeAliasHead() || (endsTypeArguments() || endsTypeParameterName()) && genericFunctionTypeAhead();
    }

    private boolean endsTypeAliasHead() {
        return endsOperand(beforeLastToken()) && thirdLastToken != null
                && "type".equals(thirdLastToken.getText());
    }

    private boolean endsTypeArguments() {
        return typeOf(beforeLastToken()) == TypeScriptLexer.MoreThan;
    }

    private boolean endsTypeParameterName() {
        return typeOf(beforeLastToken()) == TypeScriptLexer.Identifier
                && LIST_STARTS.contains(typeOf(thirdLastToken));
    }

    private boolean functionTypeOrSignatureAhead(int last) {
        return TYPE_LEADS.contains(last) && genericFunctionTypeAhead()
                || MEMBER_LEADS.contains(last) && callSignatureAhead();
    }

    /** Whether a function type follows the {@code <} just read, as in {@code <T>(x: T) => T}. */
    private boolean genericFunctionTypeAhead() {
        return arrowAt(pastTypeParametersAndParameters());
    }

    /** Whether a call signature follows the {@code <} just read, as in {@code { <T>(x: T): T }}. */
    private boolean callSignatureAhead() {
        final int past = pastTypeParametersAndParameters();
        return past > 0 && SIGNATURE_ENDS.indexOf(_input.LA(skipBlanks(past))) >= 0;
    }

    private int pastTypeParametersAndParameters() {
        final int parameters = pastBalanced(1, '<', '>');
        final int open = skipBlanks(parameters);
        return parameters >= 0 && _input.LA(open) == '(' ? pastBalanced(open + 1, '(', ')') : -1;
    }

    private boolean arrowAt(int past) {
        final int arrow = skipBlanks(past);
        return past > 0 && _input.LA(arrow) == '=' && _input.LA(arrow + 1) == '>';
    }

    private int pastBalanced(int from, int open, int close) {
        int depth = 1;
        int at = from;
        while (depth > 0 && _input.LA(at) != IntStream.EOF) {
            depth += depthChange(at, open, close);
            at++;
        }
        return depth == 0 ? at : -1;
    }

    private int depthChange(int at, int open, int close) {
        if (_input.LA(at) == open) {
            return 1;
        }
        return _input.LA(at) == close && _input.LA(at - 1) != '=' ? -1 : 0;
    }

    /** Whether the {@code <} just read opens type parameters, as in {@code <T,>(x: T) => x}, and no JSX tag. */
    private boolean typeParametersAhead() {
        final int first = skipBlanks(1);
        final int name = wordAt(first, CONST) ? skipBlanks(first + CONST.length()) : first;
        if (!isIdentifierStart(_input.LA(name))) {
            return false;
        }
        int after = name;
        while (isIdentifierPart(_input.LA(after))) {
            after++;
        }
        return typeParameterEndsAt(skipBlanks(after));
    }

    private boolean typeParameterEndsAt(int at) {
        return _input.LA(at) == ',' || _input.LA(at) == '=' || constraintAt(at);
    }

    private boolean constraintAt(int at) {
        return wordAt(at, EXTENDS) && EXTENDS_ATTRIBUTE_ENDS.indexOf(_input.LA(skipBlanks(at + EXTENDS.length()))) < 0;
    }

    private static boolean isIdentifierStart(int character) {
        return Character.isUnicodeIdentifierStart(character) || character == '_' || character == '$';
    }

    private static boolean isIdentifierPart(int character) {
        return Character.isUnicodeIdentifierPart(character) || character == '$';
    }

    private int skipBlanks(int from) {
        int at = from;
        while (Character.isWhitespace(_input.LA(at))) {
            at++;
        }
        return at;
    }

    private boolean wordAt(int at, String word) {
        for (int i = 0; i < word.length(); i++) {
            if (_input.LA(at + i) != word.charAt(i)) {
                return false;
            }
        }
        return !Character.isUnicodeIdentifierPart(_input.LA(at + word.length()));
    }

    private boolean isPostfixNot(Token last) {
        return last != null && last.getType() == TypeScriptLexer.Not && endsOperand(beforeLastToken());
    }
}
