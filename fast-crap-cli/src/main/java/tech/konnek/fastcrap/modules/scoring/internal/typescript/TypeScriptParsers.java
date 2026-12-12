package tech.konnek.fastcrap.modules.scoring.internal.typescript;

import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.DecisionState;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.StarLoopEntryState;

import java.util.Arrays;

/**
 * Builds the TypeScript parser with the decisions that no lookahead can settle cheaply made by hand: after a type
 * name, a {@code <} opens type arguments, as in TypeScript's own parser; in an expression a {@code <} is told from a
 * comparison before the parse starts; and a {@code (} on the line of the expression before it is a call, because
 * lookahead would read the whole statement to tell it from a new parenthesized statement.
 */
final class TypeScriptParsers {

    private TypeScriptParsers() {
    }

    static TypeScriptParser create(TokenStream tokens) {
        final TypeScriptParser parser = bare(tokens);
        parser.retypeTypeArguments();
        return parser;
    }

    static TypeScriptParser speculative(TokenStream tokens) {
        final TypeScriptParser parser = bare(tokens);
        parser.removeErrorListeners();
        parser.setErrorHandler(new BailErrorStrategy());
        return parser;
    }

    private static TypeScriptParser bare(TokenStream tokens) {
        final TypeScriptParser parser = new TypeScriptParser(tokens);
        parser.setInterpreter(new TypeArgumentsByHand(parser));
        return parser;
    }

    private static final class TypeArgumentsByHand extends ParserATNSimulator {

        private final TypeScriptParser parser;

        private final int decision;

        private final int operatorLoop;

        TypeArgumentsByHand(TypeScriptParser parser) {
            super(parser, TypeScriptParser._ATN, TypeScriptParser._decisionToDFA,
                    TypeScriptParser._sharedContextCache);
            this.parser = parser;
            this.decision = Arrays.stream(TypeScriptParser._ATN.decisionToState.toArray(new DecisionState[0]))
                    .filter(state -> state.ruleIndex == TypeScriptParser.RULE_typeReference)
                    .findFirst().orElseThrow().decision;
            this.operatorLoop = Arrays.stream(TypeScriptParser._ATN.decisionToState.toArray(new DecisionState[0]))
                    .filter(state -> state.ruleIndex == TypeScriptParser.RULE_singleExpression
                            && state instanceof StarLoopEntryState loop && loop.isPrecedenceDecision)
                    .findFirst().orElseThrow().decision;
        }

        @Override
        public int adaptivePredict(TokenStream input, int atDecision, ParserRuleContext outerContext) {
            if (atDecision == decision) {
                return parser.typeArgumentsFollow() ? 1 : 2;
            }
            if (atDecision == operatorLoop && parser.callFollows(outerContext)) {
                return 1;
            }
            return super.adaptivePredict(input, atDecision, outerContext);
        }
    }
}
