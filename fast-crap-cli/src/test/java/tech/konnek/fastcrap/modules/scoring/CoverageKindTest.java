package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoverageKindTest {

    private static final double THRESHOLD = 30.0;

    @TempDir
    Path dir;

    @Test
    void branch_coverage_of_a_method_with_one_of_two_branches_run_is_one_half() throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Branchy.java")
                .run("com.example.Branchy", "oneBranchRan", 1)
                .score(THRESHOLD, CoverageKind.BRANCH);

        final MethodScore row = ScoreRows.row(result, "com.example.Branchy#oneBranchRan(int)");

        assertEquals(2, row.complexity(), "complexity");
        assertEquals(0.5, row.coverage(), "coverage");
        assertEquals(2.5, row.crap(), "crap");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "a branch-free method that ran|com.example.Tiny#ranOnce(int)|1.0",
        "a branch-free method that never ran|com.example.Tiny#neverRun(int)|0.0"})
    void branch_coverage_of_a_method_without_branches_is_whether_it_ran(String label, String displayName,
            double expected) throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1)
                .score(THRESHOLD, CoverageKind.BRANCH);

        assertEquals(expected, ScoreRows.row(result, displayName).coverage());
    }

    @ParameterizedTest
    @EnumSource(value = CoverageKind.class, names = {"LINE", "BRANCH"})
    void a_method_jacoco_does_not_measure_counts_as_covered_when_its_class_was_loaded(CoverageKind kind)
            throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Mode.java")
                .run("com.example.Mode", "values")
                .score(THRESHOLD, kind);

        assertEquals(1.0, ScoreRows.row(result, "com.example.Mode#valueOf(String)").coverage());
    }

    @ParameterizedTest
    @EnumSource(value = CoverageKind.class, names = {"LINE", "BRANCH"})
    void a_method_jacoco_does_not_measure_counts_as_uncovered_when_its_class_was_never_loaded(CoverageKind kind)
            throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Mode.java", "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1)
                .score(THRESHOLD, kind);

        assertEquals(0.0, ScoreRows.row(result, "com.example.Mode#valueOf(String)").coverage());
    }

    @Test
    void line_coverage_does_not_refuse_a_class_whose_only_code_is_a_private_empty_constructor() throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Constants.java", "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1)
                .score(THRESHOLD, CoverageKind.LINE);

        assertEquals(1.0, ScoreRows.row(result, "com.example.Tiny#ranOnce(int)").coverage());
    }

    @Test
    void line_coverage_counts_a_partly_covered_line_as_covered() throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/LineKinds.java")
                .run("com.example.LineKinds", "partlyCoveredLine", true, 1, 2)
                .score(THRESHOLD, CoverageKind.LINE);

        assertEquals(0.75, ScoreRows.row(result, "com.example.LineKinds#partlyCoveredLine(boolean, int, int)")
                .coverage());
    }
}
