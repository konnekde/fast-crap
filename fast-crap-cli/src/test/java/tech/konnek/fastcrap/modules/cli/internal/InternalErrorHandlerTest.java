package tech.konnek.fastcrap.modules.cli.internal;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class InternalErrorHandlerTest {

    private final List<String> errorLines = new ArrayList<>();

    private final List<Integer> exits = new ArrayList<>();

    @Test
    void an_unexpected_failure_is_reported_as_an_internal_error_and_exits_two() {
        final InternalErrorHandler handler = new InternalErrorHandler(errorLines::add, exits::add);

        handler.uncaughtException(Thread.currentThread(), new IllegalStateException("boom"));

        assertEquals(List.of("fast-crap: internal error: java.lang.IllegalStateException: boom"), errorLines);
        assertEquals(List.of(2), exits);
    }
}
