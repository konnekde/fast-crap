package tech.konnek.fastcrap.modules.scoring;

import java.nio.file.Path;
import java.util.List;

public record SourceScoringRequest(List<Path> coverageReports, List<Path> sourceRoots, double threshold,
                                   CoverageKind coverage, ClassFilter filter) {

    public SourceScoringRequest {
        coverageReports = List.copyOf(coverageReports);
        sourceRoots = List.copyOf(sourceRoots);
        if (coverageReports.isEmpty()) {
            throw new IllegalArgumentException("at least one coverage report is required");
        }
        if (!(threshold > 0)) {
            throw new IllegalArgumentException("the threshold must be a number above 0, got " + threshold);
        }
    }
}
