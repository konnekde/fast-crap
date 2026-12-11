package tech.konnek.fastcrap.modules.scoring.internal.php;

import tech.konnek.fastcrap.modules.scoring.internal.FunctionLister;
import tech.konnek.fastcrap.modules.scoring.internal.Position;
import tech.konnek.fastcrap.modules.scoring.internal.SourceFunction;
import tech.konnek.fastcrap.modules.scoring.internal.UnparseableSource;

import org.antlr.v4.runtime.ANTLRErrorStrategy;
import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.DefaultErrorStrategy;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.atn.PredictionMode;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

public final class PhpFunctions implements FunctionLister {

    private static final long STACK_BYTES = 8L * 1024 * 1024;

    private static final int MAX_NESTING = 500;

    @Override
    public List<SourceFunction> functions(String path, String text) throws UnparseableSource {
        final FutureTask<List<SourceFunction>> task = new FutureTask<>(() -> collected(path, text));
        final Thread thread = new Thread(null, task, "php-parser", STACK_BYTES);
        thread.start();
        try {
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while parsing " + path, e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof UnparseableSource unparseable) {
                throw unparseable;
            }
            throw new IllegalStateException("cannot parse " + path, e.getCause());
        }
    }

    private static List<SourceFunction> collected(String path, String text) throws UnparseableSource {
        try {
            final FunctionCollector collector = new FunctionCollector(path);
            collector.visit(tree(text));
            return collector.functions();
        } catch (StackOverflowError e) {
            throw new UnparseableSource(new Position(1, 1), "nested too deeply");
        }
    }

    private static ParseTree tree(String text) throws UnparseableSource {
        final CommonTokenStream tokens = tokens(text);
        try {
            return parse(tokens, PredictionMode.SLL, new BailErrorStrategy());
        } catch (ParseCancellationException e) {
            tokens.seek(0);
            return parse(tokens, PredictionMode.LL, new DefaultErrorStrategy());
        }
    }

    private static CommonTokenStream tokens(String text) throws UnparseableSource {
        final PhpLexer lexer = new PhpLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(new ErrorListener());
        final CommonTokenStream tokens = new CommonTokenStream(lexer);
        try {
            tokens.fill();
        } catch (FirstSyntaxError e) {
            throw new UnparseableSource(e.at, e.getMessage());
        }
        requireShallow(tokens);
        return tokens;
    }

    private static void requireShallow(CommonTokenStream tokens) throws UnparseableSource {
        int depth = 0;
        for (Token token : tokens.getTokens()) {
            depth += nesting(token);
            if (depth > MAX_NESTING) {
                throw new UnparseableSource(new Position(token.getLine(), token.getCharPositionInLine() + 1),
                        "nested more than %d levels deep".formatted(MAX_NESTING));
            }
        }
    }

    private static int nesting(Token token) {
        return switch (token.getType()) {
            case PhpLexer.OpenRoundBracket, PhpLexer.OpenSquareBracket, PhpLexer.OpenCurlyBracket -> 1;
            case PhpLexer.CloseRoundBracket, PhpLexer.CloseSquareBracket, PhpLexer.CloseCurlyBracket -> -1;
            default -> 0;
        };
    }

    private static ParseTree parse(CommonTokenStream tokens, PredictionMode mode, ANTLRErrorStrategy strategy)
            throws UnparseableSource {
        final PhpParser parser = new PhpParser(tokens);
        parser.removeErrorListeners();
        parser.addErrorListener(new ErrorListener());
        parser.setErrorHandler(strategy);
        parser.getInterpreter().setPredictionMode(mode);
        try {
            return parser.htmlDocument();
        } catch (FirstSyntaxError e) {
            throw new UnparseableSource(e.at, e.getMessage());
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
