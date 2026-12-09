package tech.konnek.fastcrap.modules.reports;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public record ReportFiles(String projectName, List<Path> classLocations, Optional<Path> html, Optional<Path> json,
                          Optional<Path> xml) {

    public ReportFiles {
        classLocations = List.copyOf(classLocations);
    }
}
