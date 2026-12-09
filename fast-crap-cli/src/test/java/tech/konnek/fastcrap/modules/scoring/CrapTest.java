package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class CrapTest {

    private static final String CRAPPED = "com.example.Crapped#";

    @TempDir
    static Path dir;

    private static FixtureBuild build;

    @BeforeAll
    static void compileTheFixtureAndRunOneMethod() throws Exception {
        build = FixtureBuild.compile(dir, "fixtures/Crapped.java").run("com.example.Crapped", "ranOnce", 1);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void the_formula(String label, String method, double expectedCrap) throws Exception {
        assertEquals(expectedCrap, ScoreRows.row(build.score(30.0), CRAPPED + method).crap());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void the_load_against_the_threshold(String label, String method, double threshold, boolean expectedAbove,
            double expectedLoad) throws Exception {
        final MethodScore row = ScoreRows.row(build.score(threshold), CRAPPED + method);

        assertEquals(expectedAbove, row.aboveThreshold(), "above the threshold");
        assertEquals(expectedLoad, row.crapLoad(), 1e-9, "load");
    }

    static Stream<Arguments> the_load_against_the_threshold() {
        return Stream.of(
                arguments("complexity 12, never run, threshold 30: load 12 + 12 / 30", "twelveBranches(int)", 30.0,
                        true, 12.4),
                arguments("a score equal to the threshold is not above it and carries no load",
                        "fiveBranches(int)", 30.0, false, 0.0),
                arguments("a score just above the threshold carries the load", "fiveBranches(int)", 29.9, true,
                        5 + 5 / 29.9));
    }

    static Stream<Arguments> the_formula() {
        return Stream.of(
                arguments("a fully run method of complexity 1 scores 1.0", "ranOnce(int)", 1.0),
                arguments("a never-run method of complexity 1 in a loaded class scores 2.0", "neverRun(int)", 2.0),
                arguments("a never-run method of complexity 12 scores 156.0", "twelveBranches(int)", 156.0));
    }
}
