package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.method;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.stmt;

class SourceCoverageTest {

    private static final String FOUR_STATEMENTS = """
            <?php
            namespace App;
            class A {
                function run() {
                    $a = 1;
                    $b = 2;
                    $c = 3;
                    return 4;
                }
            }
            """;

    private static final String NO_STATEMENT = """
            <?php
            namespace App;
            class A {
                function run() {
                }
            }
            """;

    @ParameterizedTest(name = "{0}")
    @MethodSource("rows")
    void the_statement_coverage_of_a_method(String label, String source, String[] clover, double expected,
            @TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", source).clover(clover).score(30.0);

        assertEquals(expected, ScoreRows.row(result, "App\\A::run").coverage(), 1e-9);
    }

    static Stream<Arguments> rows() {
        return Stream.of(
                Arguments.of("3 of 4 statements covered", FOUR_STATEMENTS,
                        new String[] {method(4, "run", 1), stmt(5, 1), stmt(6, 1), stmt(7, 2), stmt(8, 0)}, 0.75),
                Arguments.of("no statements, called", NO_STATEMENT, new String[] {method(4, "run", 3)}, 1.0),
                Arguments.of("no statements, not called", NO_STATEMENT, new String[] {method(4, "run", 0)}, 0.0),
                Arguments.of("statements present, none hit", FOUR_STATEMENTS,
                        new String[] {method(4, "run", 0), stmt(5, 0), stmt(6, 0), stmt(7, 0), stmt(8, 0)}, 0.0));
    }
}
