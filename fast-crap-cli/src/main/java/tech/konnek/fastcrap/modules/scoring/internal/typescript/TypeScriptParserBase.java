package tech.konnek.fastcrap.modules.scoring.internal.typescript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.misc.ParseCancellationException;

import java.util.*;

/**
 * The parser methods the TypeScript grammar calls from its predicates.
 */
public abstract class TypeScriptParserBase extends ScriptParserBase {

    private static final ParserTokens TOKENS = new ParserTokens(TypeScriptParser.OpenBrace,
            TypeScriptParser.CloseBrace, TypeScriptParser.Function_, TypeScriptParser.WhiteSpaces,
            TypeScriptParser.LineTerminator, TypeScriptParser.MultiLineComment);

    private static final String READONLY = "readonly";

    private static final String ABSTRACT = "abstract";

    private static final String DECLARE = "declare";

    private static final String TYPE = "type";

    private static final int THIRD = 3;

    private static final int FOURTH = 4;

    private static final Set<String> CLASS_MODIFIERS = Set.of("public", "private", "protected", "static", READONLY,
            ABSTRACT, "override", DECLARE, "accessor");

    private static final Set<Integer> SIGNS = Set.of(TypeScriptParser.Plus, TypeScriptParser.Minus);

    private static final Set<Integer> READONLY_MODIFIER = Set.of(TypeScriptParser.Readonly);

    private static final Set<String> KEYWORD_TYPES = Set.of("any", "unknown", "never", "undefined", "string", "number",
            "boolean", "bigint", "symbol", "object");

    private final BitSet unclosedTypeArguments = new BitSet();

    public TypeScriptParserBase(TokenStream input) {
        super(input, TOKENS);
    }

    /**
     * Whether the next token is the contextual keyword and a name follows it on the same line, as in
     * {@code type A = ...} but not in {@code type = next();}.
     */
    protected boolean keywordBeforeName(String keyword) {
        return n(keyword) && isName(_input.LT(2)) && _input.LT(2).getLine() == _input.LT(1).getLine();
    }

    private static boolean isName(Token token) {
        return switch (token.getType()) {
            case TypeScriptParser.Identifier, TypeScriptParser.Async,
                    TypeScriptParser.As, TypeScriptParser.From, TypeScriptParser.Yield, TypeScriptParser.Of,
                    TypeScriptParser.Satisfies, TypeScriptParser.Public, TypeScriptParser.Private,
                    TypeScriptParser.Protected, TypeScriptParser.Readonly, TypeScriptParser.Override -> true;
            default -> false;
        };
    }

    /**
     * Whether exactly {@code count} greater-than signs follow one another with nothing between: the lexer never
     * joins them, so that {@code Array<Array<number>>} closes two type argument lists, and a right shift is
     * read here.
     */
    protected boolean adjacentMoreThans(int count) {
        int run = 0;
        while (_input.LT(run + 1).getType() == TypeScriptParser.MoreThan
                && (run == 0 || _input.LT(run).getStopIndex() + 1 == _input.LT(run + 1).getStartIndex())) {
            run++;
        }
        return run == count;
    }

    /** Whether a member starts with the modifier and a member name follows it, as in {@code readonly id: string}. */
    protected boolean memberModifierAhead(String modifier) {
        return n(modifier) && startsMemberName(_input.LT(2));
    }

    /** Whether the member is an accessor, as in {@code get total(): number}, and not a member named get. */
    protected boolean accessorAhead(String accessor) {
        return n(accessor) && startsMemberName(_input.LT(2)) && _input.LT(2).getLine() == _input.LT(1).getLine();
    }

    private static boolean startsMemberName(Token token) {
        return switch (token.getType()) {
            case TypeScriptParser.StringLiteral, TypeScriptParser.DecimalLiteral, TypeScriptParser.HexIntegerLiteral,
                    TypeScriptParser.OctalIntegerLiteral, TypeScriptParser.OctalIntegerLiteral2,
                    TypeScriptParser.BinaryIntegerLiteral, TypeScriptParser.OpenBracket, TypeScriptParser.Hashtag
                    -> true;
            default -> isIdentifierName(token);
        };
    }

    private static boolean isIdentifierName(Token token) {
        final String text = token.getText();
        return token.getType() != Token.EOF && token.getType() != TypeScriptParser.TemplateStringAtom
                && !text.isEmpty() && Character.isJavaIdentifierStart(text.charAt(0));
    }

    /** Whether the member is an index signature, as in {@code readonly [key: string]: T}. */
    protected boolean indexSignatureAhead() {
        final int bracket = n(READONLY) && _input.LT(2).getType() == TypeScriptParser.OpenBracket ? 2 : 1;
        return _input.LT(bracket).getType() == TypeScriptParser.OpenBracket && isName(_input.LT(bracket + 1))
                && _input.LT(bracket + 2).getType() == TypeScriptParser.Colon;
    }

    /** Whether a return type is an assertion, as in {@code asserts x is Cart} or {@code asserts x}. */
    protected boolean assertsAhead() {
        return n("asserts") && (_input.LT(2).getType() == TypeScriptParser.This || isName(_input.LT(2)))
                && _input.LT(2).getLine() == _input.LT(1).getLine();
    }

    /** Whether a return type is a type predicate, as in {@code x is Cart} or {@code this is Cart}. */
    protected boolean predicateAhead() {
        return (_input.LT(1).getType() == TypeScriptParser.This || isName(_input.LT(1)))
                && _input.LT(2).getText().equals("is") && _input.LT(2).getLine() == _input.LT(1).getLine();
    }

    /** Whether {@code abstract} marks the class that follows it, and is no name used as a statement. */
    protected boolean abstractClassAhead() {
        return n(ABSTRACT) && _input.LT(2).getType() == TypeScriptParser.Class;
    }

    /** Whether the next word is a modifier of the class member after it, and no member of that name. */
    protected boolean classModifierAhead() {
        return CLASS_MODIFIERS.contains(_input.LT(1).getText())
                && (startsMemberName(_input.LT(2)) || _input.LT(2).getType() == TypeScriptParser.Multiply);
    }

    /** Whether {@code import type} comes before what is imported, and is no default import named type. */
    protected boolean typeImportAhead() {
        final Token after = _input.LT(2);
        return n(TYPE) && switch (after.getType()) {
            case TypeScriptParser.OpenBrace, TypeScriptParser.Multiply -> true;
            case TypeScriptParser.From -> _input.LT(THIRD).getType() != TypeScriptParser.StringLiteral;
            default -> isName(after);
        };
    }

    /** Whether {@code await using} declares a name on the same line, and is no await of a variable named using. */
    protected boolean awaitUsingAhead() {
        final Token name = _input.LT(THIRD);
        return _input.LT(1).getType() == TypeScriptParser.Await && _input.LT(2).getText().equals("using")
                && isName(name) && name.getLine() == _input.LT(2).getLine();
    }

    /** Whether {@code export type} comes before a list or a star, and is no type alias. */
    protected boolean typeExportAhead() {
        return n(TYPE) && (_input.LT(2).getType() == TypeScriptParser.OpenBrace
                || _input.LT(2).getType() == TypeScriptParser.Multiply);
    }

    /** Whether {@code type} in an import list marks one name as a type, as in {@code { type A, b }}. */
    protected boolean typeModifierAhead() {
        final Token after = _input.LT(2);
        return n(TYPE) && (isName(after) || after.getType() == TypeScriptParser.StringLiteral)
                && (after.getType() != TypeScriptParser.As || typeNamedAs());
    }

    private boolean typeNamedAs() {
        final int third = _input.LT(THIRD).getType();
        return endsSpecifier(third) || third == TypeScriptParser.As && !endsSpecifier(_input.LT(FOURTH).getType());
    }

    private static boolean endsSpecifier(int type) {
        return type == TypeScriptParser.Comma || type == TypeScriptParser.CloseBrace;
    }

    /** Whether the statement is ambient, as in {@code declare const c: number;}, and not a name used as one. */
    protected boolean declareAhead() {
        return n(DECLARE) && isIdentifierName(_input.LT(2)) && _input.LT(2).getLine() == _input.LT(1).getLine();
    }

    /** Whether the statement is a module named by a string, as in {@code declare module 'm' { }}. */
    protected boolean moduleOfStringAhead() {
        return n("module") && _input.LT(2).getType() == TypeScriptParser.StringLiteral;
    }

    /** Whether an object type is a mapped type: {@code { [K in keyof T]: T[K] }}, with its modifiers. */
    protected boolean mappedTypeAhead() {
        final int at = skipOptional(skipOptional(2, SIGNS), READONLY_MODIFIER);
        return _input.LT(at).getType() == TypeScriptParser.OpenBracket && isName(_input.LT(at + 1))
                && _input.LT(at + 2).getType() == TypeScriptParser.In;
    }

    private int skipOptional(int at, Set<Integer> types) {
        return types.contains(_input.LT(at).getType()) ? at + 1 : at;
    }

    /** Whether a tuple element starts with its label, as in {@code first: string} or {@code ...rest?: T[]}. */
    protected boolean labeledTupleElementAhead() {
        final int name = _input.LT(1).getType() == TypeScriptParser.Ellipsis ? 2 : 1;
        final int after = _input.LT(name + 1).getType() == TypeScriptParser.QuestionMark ? name + 2 : name + 1;
        return _input.LT(after).getType() == TypeScriptParser.Colon;
    }

    /** Whether the next token is the type operator, as in {@code keyof T}, with a type after it. */
    protected boolean typeOperatorAhead(String operator) {
        return n(operator) && startsType(_input.LT(2));
    }

    private static boolean startsType(Token token) {
        return isName(token) || switch (token.getType()) {
            case TypeScriptParser.Typeof, TypeScriptParser.Void, TypeScriptParser.This, TypeScriptParser.NullLiteral,
                    TypeScriptParser.BooleanLiteral, TypeScriptParser.StringLiteral, TypeScriptParser.DecimalLiteral,
                    TypeScriptParser.OpenParen, TypeScriptParser.OpenBracket, TypeScriptParser.OpenBrace,
                    TypeScriptParser.Minus, TypeScriptParser.New, TypeScriptParser.Import, TypeScriptParser.BackTick
                    -> true;
            default -> false;
        };
    }

    /**
     * Whether the tokens from here on are type arguments that make sense in an expression, as in
     * {@code f<A<B>>(x)}, and not a comparison as in {@code a < b}. TypeScript's own rule: they parse as a type
     * argument list and the token after them can follow one.
     */
    private int typeArgumentsKind() {
        final int start = _input.index();
        if (unclosedTypeArguments.get(start)) {
            return TypeScriptParser.LessThan;
        }
        final int mark = _input.mark();
        try {
            final TypeScriptParser speculative = TypeScriptParsers.speculative(_input);
            speculative.typeArguments();
            final int next = _input.LA(1);
            if (!canFollowTypeArguments(_input.LT(1))) {
                return TypeScriptParser.LessThan;
            }
            return next == TypeScriptParser.OpenParen || next == TypeScriptParser.BackTick
                    ? TypeScriptParser.TypeOpen : TypeScriptParser.InstantiationOpen;
        } catch (ParseCancellationException e) {
            if (e.getCause() instanceof RecognitionException failure) {
                rememberUnclosed(failure);
            }
            return TypeScriptParser.LessThan;
        } finally {
            _input.seek(start);
            _input.release(mark);
        }
    }

    /**
     * A type argument list still open where a parse failed fails alone as well, so that the {@code <} of a long
     * chain such as {@code a < a < b} is parsed once and not once per {@code <}.
     */
    private void rememberUnclosed(RecognitionException failure) {
        for (RuleContext context = failure.getCtx(); context != null; context = context.parent) {
            if (context instanceof TypeScriptParser.TypeArgumentsContext typeArguments) {
                unclosedTypeArguments.set(typeArguments.getStart().getTokenIndex());
            }
        }
    }

    /**
     * Marks every {@code <} that opens type arguments of a call, so that the expression rules tell it from a
     * comparison by its token alone and need no lookahead across what follows.
     */
    protected void retypeTypeArguments() {
        final int start = _input.index();
        for (int i = 0; i < _input.size(); i++) {
            final Token token = _input.get(i);
            if (token.getType() == TypeScriptParser.LessThan) {
                _input.seek(i);
                ((WritableToken) token).setType(typeArgumentsKind());
            }
        }
        _input.seek(start);
    }

    protected boolean typeArgumentsFollow() {
        final int next = _input.LA(1);
        return (next == TypeScriptParser.LessThan || next == TypeScriptParser.TypeOpen
                || next == TypeScriptParser.InstantiationOpen) && !lineBreakBefore(_input.LT(1))
                && !KEYWORD_TYPES.contains(_input.LT(-1).getText());
    }

    protected boolean callFollows(ParserRuleContext operand) {
        return switch (_input.LA(1)) {
            case TypeScriptParser.OpenBracket -> !lineBreakBefore(_input.LT(1));
            case TypeScriptParser.OpenParen, TypeScriptParser.TypeOpen, TypeScriptParser.InstantiationOpen ->
                    !lineBreakBefore(_input.LT(1))
                            && !(operand.getParent() instanceof TypeScriptParser.NewExpressionContext);
            default -> false;
        };
    }

    private boolean canFollowTypeArguments(Token token) {
        return switch (token.getType()) {
            case TypeScriptParser.OpenParen, TypeScriptParser.BackTick -> true;
            case TypeScriptParser.LessThan, TypeScriptParser.MoreThan, TypeScriptParser.Plus,
                    TypeScriptParser.Minus -> false;
            default -> lineBreakBefore(token) || isBinaryOperator(token) || !startsExpression(token);
        };
    }

    private static boolean isBinaryOperator(Token token) {
        return switch (token.getType()) {
            case TypeScriptParser.As, TypeScriptParser.In, TypeScriptParser.Instanceof, TypeScriptParser.And,
                    TypeScriptParser.Or, TypeScriptParser.NullCoalesce, TypeScriptParser.BitOr,
                    TypeScriptParser.BitXOr, TypeScriptParser.BitAnd, TypeScriptParser.Equals_,
                    TypeScriptParser.NotEquals, TypeScriptParser.IdentityEquals, TypeScriptParser.IdentityNotEquals,
                    TypeScriptParser.LessThanEquals, TypeScriptParser.GreaterThanEquals,
                    TypeScriptParser.LeftShiftArithmetic, TypeScriptParser.Multiply, TypeScriptParser.Divide,
                    TypeScriptParser.Modulus, TypeScriptParser.Power, TypeScriptParser.QuestionMark,
                    TypeScriptParser.Assign -> true;
            default -> false;
        };
    }

    private static boolean startsExpression(Token token) {
        return isName(token) || switch (token.getType()) {
            case TypeScriptParser.OpenParen, TypeScriptParser.OpenBracket, TypeScriptParser.OpenBrace,
                    TypeScriptParser.Not, TypeScriptParser.BitNot, TypeScriptParser.PlusPlus,
                    TypeScriptParser.MinusMinus, TypeScriptParser.Typeof, TypeScriptParser.Void,
                    TypeScriptParser.Delete, TypeScriptParser.New, TypeScriptParser.Function_,
                    TypeScriptParser.Class, TypeScriptParser.This, TypeScriptParser.Super,
                    TypeScriptParser.NullLiteral, TypeScriptParser.BooleanLiteral, TypeScriptParser.StringLiteral,
                    TypeScriptParser.DecimalLiteral, TypeScriptParser.HexIntegerLiteral,
                    TypeScriptParser.RegularExpressionLiteral, TypeScriptParser.BackTick, TypeScriptParser.Await,
                    TypeScriptParser.Import -> true;
            default -> false;
        };
    }

}
