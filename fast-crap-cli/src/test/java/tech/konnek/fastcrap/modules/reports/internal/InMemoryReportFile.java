package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import java.nio.file.Path;
import java.util.*;

class InMemoryReportFile implements ReportFile {

    private final List<Path> saved = new ArrayList<>();

    List<Path> written() {
        return saved;
    }

    @Override
    public void save(ScoringResult result, ReportFiles files, Path file) {
        saved.add(file);
    }
}
