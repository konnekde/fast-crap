package tech.konnek.fastcrap.modules.cli.internal;

import java.util.function.*;

/** What the command line does with a failure nothing expected: report one line on standard error and exit with 2. */
public final class InternalErrorHandler implements Thread.UncaughtExceptionHandler {

    private final Consumer<String> errorLine;

    private final IntConsumer exit;

    public InternalErrorHandler(Consumer<String> errorLine, IntConsumer exit) {
        this.errorLine = errorLine;
        this.exit = exit;
    }

    @Override
    public void uncaughtException(Thread thread, Throwable failure) {
        errorLine.accept("fast-crap: internal error: " + failure);
        exit.accept(2);
    }
}
