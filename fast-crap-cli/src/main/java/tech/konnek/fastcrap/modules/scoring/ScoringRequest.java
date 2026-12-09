package tech.konnek.fastcrap.modules.scoring;

import java.nio.file.Path;
import java.util.List;

public record ScoringRequest(List<Path> classLocations, List<Path> execFiles, double threshold,
                             CoverageKind coverage, ClassFilter filter) {

    public ScoringRequest {
        classLocations = List.copyOf(classLocations);
        execFiles = List.copyOf(execFiles);
        if (classLocations.isEmpty()) {
            throw new IllegalArgumentException("at least one class location is required");
        }
        if (!(threshold > 0)) {
            throw new IllegalArgumentException("the threshold must be a number above 0, got " + threshold);
        }
    }
}
