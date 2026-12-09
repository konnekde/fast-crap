package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.ScoreRows;

import org.jacoco.core.analysis.Analyzer;
import org.jacoco.core.tools.ExecFileLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverageTest {

    private static final double THRESHOLD = 30.0;

    @TempDir
    Path dir;

    @Test
    void a_straight_line_method_run_fully_is_covered_completely() throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Crapped.java")
                .run("com.example.Crapped", "ranOnce", 1)
                .score(THRESHOLD);

        final MethodScore row = ScoreRows.row(result, "com.example.Crapped#ranOnce(int)");

        assertEquals(1, row.complexity(), "complexity");
        assertEquals(1.0, row.coverage(), "coverage");
        assertEquals(1.0, row.crap(), "crap");
    }

    @Test
    void a_method_whose_one_branch_ran_has_the_instruction_ratio_jacoco_reports() throws Exception {
        final FixtureBuild build = FixtureBuild.compile(dir, "fixtures/Branchy.java")
                .run("com.example.Branchy", "oneBranchRan", 1);

        final double coverage = ScoreRows.row(build.score(THRESHOLD), "com.example.Branchy#oneBranchRan(int)")
                .coverage();

        assertTrue(coverage > 0 && coverage < 1, "partly covered: " + coverage);
        assertEquals(jacocoInstructionRatio(build, "com/example/Branchy", "oneBranchRan"), coverage);
    }

    @Test
    void a_method_that_never_ran_in_a_loaded_class_is_not_covered() throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Crapped.java")
                .run("com.example.Crapped", "ranOnce", 1)
                .score(THRESHOLD);

        assertEquals(0.0, ScoreRows.row(result, "com.example.Crapped#neverRun(int)").coverage());
    }

    @Test
    void a_lambda_that_never_ran_in_a_loaded_class_is_not_covered() throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Constructs.java")
                .run("com.example.Constructs", "lambdaHost")
                .score(THRESHOLD);

        assertEquals(0.0, ScoreRows.row(result, "com.example.Constructs#lambda$lambdaHost$0(int)").coverage());
    }

    @Test
    void a_class_the_tests_never_loaded_is_not_covered() throws Exception {
        final ScoringResult result = FixtureBuild.compile(dir, "fixtures/Crapped.java", "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1)
                .score(THRESHOLD);

        assertEquals(0.0, ScoreRows.row(result, "com.example.Crapped#ranOnce(int)").coverage());
    }

    private static double jacocoInstructionRatio(FixtureBuild build, String className, String methodName)
            throws IOException {
        final ExecFileLoader loader = new ExecFileLoader();
        loader.load(build.exec().toFile());
        final List<Double> ratios = new ArrayList<>();
        new Analyzer(loader.getExecutionDataStore(), coverage -> coverage.getMethods().stream()
                .filter(method -> coverage.getName().equals(className) && method.getName().equals(methodName))
                .forEach(method -> ratios.add(method.getInstructionCounter().getCoveredRatio())))
                .analyzeAll(build.classes().toFile());
        return ratios.get(0);
    }
}
