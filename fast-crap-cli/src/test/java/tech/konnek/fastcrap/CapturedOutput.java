package tech.konnek.fastcrap;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Holds what standard output and standard error print from construction until {@link #close()}, restoring both. */
public final class CapturedOutput implements AutoCloseable {

    private final PrintStream originalOut = System.out;

    private final PrintStream originalErr = System.err;

    private final ByteArrayOutputStream printed = new ByteArrayOutputStream();

    private final PrintStream capture = new PrintStream(printed, true, StandardCharsets.UTF_8);

    public CapturedOutput() {
        System.setOut(capture);
        System.setErr(capture);
    }

    public String text() {
        return printed.toString(StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        System.setOut(originalOut);
        System.setErr(originalErr);
        capture.close();
    }
}
