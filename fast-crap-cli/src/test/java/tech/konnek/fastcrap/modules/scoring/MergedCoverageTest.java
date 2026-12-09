package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MergedCoverageTest {

    private static final double THRESHOLD = 30.0;

    private static final String HALF_RUN_METHOD = "com.example.Branchy#oneBranchRan(int)";

    @TempDir
    Path dir;

    private FixtureBuild unitLane;

    private FixtureBuild integrationLane;

    @BeforeEach
    void runEachHalfInItsOwnLane() throws Exception {
        unitLane = FixtureBuild.compile(dir.resolve("unit"), "fixtures/Branchy.java")
                .run("com.example.Branchy", "oneBranchRan", 1);
        integrationLane = FixtureBuild.compile(dir.resolve("integration"), "fixtures/Branchy.java")
                .run("com.example.Branchy", "oneBranchRan", -1);
    }

    private double coverageWith(Path... execFiles) throws Exception {
        return ScoreRows.row(FixtureBuild.scoreTogether(List.of(unitLane.classes()), List.of(execFiles), THRESHOLD),
                HALF_RUN_METHOD).coverage();
    }

    @Test
    void a_method_each_lane_ran_half_of_is_fully_covered_with_both_coverage_files() throws Exception {
        assertEquals(1.0, coverageWith(unitLane.exec(), integrationLane.exec()));
    }

    @Test
    void a_method_each_lane_ran_half_of_is_partly_covered_with_either_coverage_file_alone() throws Exception {
        final double unitOnly = coverageWith(unitLane.exec());
        final double integrationOnly = coverageWith(integrationLane.exec());

        assertTrue(unitOnly > 0 && unitOnly < 1, "unit lane alone: " + unitOnly);
        assertTrue(integrationOnly > 0 && integrationOnly < 1, "integration lane alone: " + integrationOnly);
    }
}
