package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.List;

/** The files of one report, and whether the report counts lines only. */
public record CoverageFiles(List<FileCoverage> files, boolean lineOnly) {

    public CoverageFiles {
        files = List.copyOf(files);
    }

    public boolean hasBranches() {
        return files.stream().anyMatch(file -> !file.branches().isEmpty());
    }

    public static CoverageFiles ofStatements(List<FileCoverage> files) {
        return new CoverageFiles(files, false);
    }

    public static CoverageFiles ofLines(List<FileCoverage> files) {
        return new CoverageFiles(files, true);
    }
}
