package tech.konnek.fastcrap.modules.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;

import static org.junit.jupiter.api.Assertions.*;

class FastCrapCommandTest {

    private static final String LINE_OUTSIDE_ANY_FILE = """
            <coverage><project><line num="1" count="1" type="stmt"/></project></coverage>
            """;

    @Test
    void an_unexpected_failure_ends_as_an_internal_error_on_standard_error_with_exit_code_two(@TempDir Path dir)
            throws Exception {
        final Path report = Files.writeString(dir.resolve("clover.xml"), LINE_OUTSIDE_ANY_FILE);

        final Process child = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), FastCrapCommand.class.getName(),
                "--coverage-report", report.toString(), "--threshold", "30")
                .directory(dir.toFile()).redirectErrorStream(true).start();
        final String output = new String(child.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertEquals(2, child.waitFor());
        assertTrue(output.startsWith("fast-crap: internal error: java.util.NoSuchElementException"), output);
    }
}
