package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static tech.konnek.fastcrap.modules.scoring.IstanbulProject.branch;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.*;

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

    @ParameterizedTest(name = "{0}")
    @MethodSource("lineRows")
    void the_line_coverage_of_a_method(String label, String source, String[] clover, double expected,
            @TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", source).clover(clover)
                .coverage(CoverageKind.LINE).score(30.0);

        assertEquals(expected, ScoreRows.row(result, "App\\A::run").coverage(), 1e-9);
    }

    static Stream<Arguments> lineRows() {
        return Stream.of(
                Arguments.of("2 of 3 lines hit", FOUR_STATEMENTS,
                        new String[] {method(4, "run", 1), stmt(5, 1), stmt(6, 0), stmt(7, 2)}, 2.0 / 3),
                Arguments.of("no lines, called", NO_STATEMENT, new String[] {method(4, "run", 3)}, 1.0),
                Arguments.of("no lines, not called", NO_STATEMENT, new String[] {method(4, "run", 0)}, 0.0),
                Arguments.of("lines present, none hit, called", FOUR_STATEMENTS,
                        new String[] {method(4, "run", 1), stmt(5, 0), stmt(6, 0), stmt(7, 0)}, 0.0));
    }

    private static final String FOUR_BRANCHES = """
            function f(a, b) {
              if (a) { x(); }
              if (b) { y(); }
              return a ? 1 : 2;
            }
            """;

    private static final IstanbulProject.Hit CALLED = IstanbulProject.call(1, 9, 1);

    @ParameterizedTest(name = "{0}")
    @MethodSource("branchRows")
    void the_branch_coverage_of_a_method(String label, List<IstanbulProject.Hit> hits, double expected,
            @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/f.js", FOUR_BRANCHES).istanbul(hits)
                .coverage(CoverageKind.BRANCH).score(30.0);

        assertEquals(expected, ScoreRows.row(result, dir + "/src/f.js#f").coverage(), 1e-9);
    }

    static Stream<Arguments> branchRows() {
        return Stream.of(
                Arguments.of("1 of 4 branches hit",
                        List.of(CALLED, branch(2, 2, 1L), branch(3, 2, 0L), branch(4, 9, 0L), branch(4, 13, 0L)), 0.25),
                Arguments.of("no branches, called", List.of(IstanbulProject.call(1, 9, 3)), 1.0),
                Arguments.of("no branches, not called", List.of(IstanbulProject.call(1, 9, 0)), 0.0),
                Arguments.of("branches present, none hit, called", List.of(CALLED, branch(2, 2, 0L), branch(3, 2, 0L)),
                        0.0),
                Arguments.of("no branches and no call count: nothing says it ran",
                        List.of(IstanbulProject.stmt(2, 2, 1)), 0.0));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = CoverageKind.class, names = {"LINE", "BRANCH"})
    void a_function_that_never_ran_scores_zero_whatever_its_lines_and_branches_say(CoverageKind kind,
            @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/f.js", FOUR_BRANCHES)
                .istanbul(IstanbulProject.call(1, 9, 0), IstanbulProject.stmt(2, 2, 1), branch(2, 2, 1L))
                .coverage(kind).score(30.0);

        assertEquals(0.0, ScoreRows.row(result, dir + "/src/f.js#f").coverage());
    }
}
