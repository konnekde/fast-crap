package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoringSummaryTest {

    @TempDir
    static Path dir;

    private static FixtureBuild ranked;

    private static FixtureBuild ties;

    @BeforeAll
    static void compileTheFixtures() throws Exception {
        ranked = FixtureBuild.compile(dir.resolve("ranked"), "fixtures/Ranked.java");
        ties = FixtureBuild.compile(dir.resolve("ties"), "fixtures/Ties.java");
    }

    @Test
    void counts_the_methods_and_those_above_the_threshold() throws Exception {
        final Summary summary = ranked.scoreWithoutCoverage(10.0).summary();

        assertEquals(3, summary.methods(), "methods");
        assertEquals(2, summary.aboveThreshold(), "above the threshold");
    }

    @Test
    void the_highest_score_and_the_sum_of_the_loads() throws Exception {
        final Summary summary = ranked.scoreWithoutCoverage(10.0).summary();

        assertEquals(42.0, summary.highest(), "highest");
        assertEquals(3 + 3 / 10.0 + 6 + 6 / 10.0, summary.crapLoad(), 1e-9, "CRAP load");
    }

    @Test
    void the_share_above_the_threshold_is_not_an_integer_division() throws Exception {
        assertEquals(100.0 / 3, ranked.scoreWithoutCoverage(20.0).summary().percentAboveThreshold(), 1e-9);
    }

    @Test
    void scores_come_worst_first_whatever_the_declaration_order() throws Exception {
        final List<String> names = ranked.scoreWithoutCoverage(10.0).scores().stream()
                .map(score -> score.id().displayName()).toList();

        assertEquals(List.of("com.example.Ranked#high(int)", "com.example.Ranked#middle(int)",
                "com.example.Ranked#low()"), names);
    }

    @Test
    void equal_scores_come_in_display_name_order() throws Exception {
        final List<String> names = ties.scoreWithoutCoverage(10.0).scores().stream()
                .map(score -> score.id().displayName()).toList();

        assertEquals(List.of("com.example.Ties#alpha()", "com.example.Ties#mid()", "com.example.Ties#zeta()"),
                names);
    }
}
