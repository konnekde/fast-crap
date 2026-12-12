package tech.konnek.fastcrap.modules.scoring.internal;

import org.antlr.v4.runtime.ANTLRErrorStrategy;
import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.DefaultErrorStrategy;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.PredictionMode;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.tree.ParseTree;

import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/**
 * Parses a source file with one ANTLR grammar: on a thread with a large stack, a fast pass then a full pass, the
 * first syntax error as {@link UnparseableSource}, and a file nested too deeply refused.
 */
public final class Parsing<P extends Parser> {

    private static final long STACK_BYTES = 8L * 1024 * 1024;

    private static final int MAX_NESTING = 500;

    private final Function<CharStream, Lexer> lexer;

    private final Function<TokenStream, P> parser;

    private final Function<P, ParseTree> start;

    private final IntUnaryOperator nesting;

    private final Duration budget;

    public Parsing(Function<CharStream, Lexer> lexer, Function<TokenStream, P> parser,
                   Function<P, ParseTree> start, IntUnaryOperator nesting, Duration budget) {
        this.lexer = lexer;
        this.parser = parser;
        this.start = start;
        this.nesting = nesting;
        this.budget = budget;
    }

    public <T> T run(String path, String text, Function<ParseTree, T> collect) throws UnparseableSource {
        final FutureTask<T> task = new FutureTask<>(() -> collected(text, collect));
        final Thread thread = new Thread(null, task, "source-parser", STACK_BYTES);
        thread.setDaemon(true);
        thread.start();
        try {
            return task.get(budget.toNanos(), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            task.cancel(true);
            throw new UnparseableSource(new Position(1, 1), "took longer than " + budget.toSeconds() + " s");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ParseInterrupted(path, e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof UnparseableSource unparseable) {
                throw unparseable;
            }
            throw new IllegalStateException("cannot parse " + path, e.getCause());
        }
    }

    private <T> T collected(String text, Function<ParseTree, T> collect) throws UnparseableSource {
        try {
            return collect.apply(tree(text));
        } catch (StackOverflowError e) {
            throw new UnparseableSource(new Position(1, 1), "nested too deeply");
        }
    }

    private ParseTree tree(String text) throws UnparseableSource {
        final CommonTokenStream tokens = tokens(text);
        try {
            return parse(tokens, PredictionMode.SLL, new BailErrorStrategy());
        } catch (ParseCancellationException e) {
            tokens.seek(0);
            return parse(tokens, PredictionMode.LL, new DefaultErrorStrategy());
        }
    }

    private CommonTokenStream tokens(String text) throws UnparseableSource {
        final Lexer source = lexer.apply(CharStreams.fromString(text));
        source.removeErrorListeners();
        source.addErrorListener(new ErrorListener());
        final CommonTokenStream tokens = new InterruptibleTokens(source);
        try {
            tokens.fill();
        } catch (FirstSyntaxError e) {
            throw new UnparseableSource(e.at, e.getMessage());
        }
        requireShallow(tokens);
        return tokens;
    }

    private void requireShallow(CommonTokenStream tokens) throws UnparseableSource {
        int depth = 0;
        for (Token token : tokens.getTokens()) {
            depth += nesting.applyAsInt(token.getType());
            if (depth > MAX_NESTING) {
                throw new UnparseableSource(new Position(token.getLine(), token.getCharPositionInLine() + 1),
                        "nested more than %d levels deep".formatted(MAX_NESTING));
            }
        }
    }

    private ParseTree parse(CommonTokenStream tokens, PredictionMode mode, ANTLRErrorStrategy strategy)
            throws UnparseableSource {
        final P grammar = parser.apply(tokens);
        grammar.removeErrorListeners();
        grammar.addErrorListener(new ErrorListener());
        grammar.setErrorHandler(strategy);
        grammar.getInterpreter().setPredictionMode(mode);
        try {
            return start.apply(grammar);
        } catch (FirstSyntaxError e) {
            throw new UnparseableSource(e.at, e.getMessage());
        }
    }

    private static final class InterruptibleTokens extends CommonTokenStream {

        InterruptibleTokens(Lexer source) {
            super(source);
        }

        @Override
        protected int fetch(int n) {
            stopIfInterrupted();
            return super.fetch(n);
        }

        @Override
        public void consume() {
            stopIfInterrupted();
            super.consume();
        }

        private static void stopIfInterrupted() {
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("parse stopped");
            }
        }
    }

    private static final class ErrorListener extends BaseErrorListener {

        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String message, RecognitionException cause) {
            throw new FirstSyntaxError(new Position(line, charPositionInLine + 1), message);
        }
    }

    private static final class FirstSyntaxError extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final transient Position at;

        FirstSyntaxError(Position at, String message) {
            super(message);
            this.at = at;
        }
    }
}
