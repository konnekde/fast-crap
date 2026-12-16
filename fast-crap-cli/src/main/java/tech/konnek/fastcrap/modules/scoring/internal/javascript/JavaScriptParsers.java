package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.*;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Builds the JavaScript parser with the decisions that no lookahead can settle cheaply made by hand: a {@code (} or
 * {@code [} on the line of the expression before it is a call or an index, and a statement that starts with
 * {@code class} is a declaration, because lookahead would read the whole statement to tell them from the
 * alternative.
 */
final class JavaScriptParsers {

    private JavaScriptParsers() {
    }

    static JavaScriptParser create(TokenStream tokens) {
        final JavaScriptParser parser = new JavaScriptParser(tokens);
        parser.setInterpreter(new DecisionsByHand(parser));
        return parser;
    }

    private static final class DecisionsByHand extends ParserATNSimulator {

        private final JavaScriptParser parser;

        private final int operatorLoop;

        private final int statement;

        private final int classDeclaration;

        DecisionsByHand(JavaScriptParser parser) {
            super(parser, JavaScriptParser._ATN, JavaScriptParser._decisionToDFA,
                    JavaScriptParser._sharedContextCache);
            this.parser = parser;
            final DecisionState[] decisions = JavaScriptParser._ATN.decisionToState.toArray(new DecisionState[0]);
            this.operatorLoop = Arrays.stream(decisions)
                    .filter(state -> state.ruleIndex == JavaScriptParser.RULE_singleExpression
                            && state instanceof StarLoopEntryState loop && loop.isPrecedenceDecision)
                    .findFirst().orElseThrow().decision;
            final DecisionState statements = Arrays.stream(decisions)
                    .filter(state -> state.ruleIndex == JavaScriptParser.RULE_statement)
                    .findFirst().orElseThrow();
            this.statement = statements.decision;
            this.classDeclaration = alternativeCalling(statements, JavaScriptParser.RULE_classDeclaration);
        }

        private static int alternativeCalling(DecisionState decision, int rule) {
            return IntStream.range(0, decision.getNumberOfTransitions())
                    .filter(alt -> decision.transition(alt).target.transition(0) instanceof RuleTransition call
                            && call.ruleIndex == rule)
                    .findFirst().orElseThrow() + 1;
        }

        @Override
        public int adaptivePredict(TokenStream input, int atDecision, ParserRuleContext outerContext) {
            final int alternative = atDecision == operatorLoop ? parser.operatorLoopAlternative(outerContext)
                    : statementAlternative(input, atDecision);
            return alternative == ATN.INVALID_ALT_NUMBER ? super.adaptivePredict(input, atDecision, outerContext)
                    : alternative;
        }

        private int statementAlternative(TokenStream input, int atDecision) {
            return atDecision == statement && input.LA(1) == JavaScriptParser.Class ? classDeclaration
                    : ATN.INVALID_ALT_NUMBER;
        }
    }
}
