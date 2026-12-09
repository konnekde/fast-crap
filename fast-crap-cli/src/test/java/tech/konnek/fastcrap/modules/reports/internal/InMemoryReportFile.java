package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

class InMemoryReportFile implements ReportFile {

    private final List<Path> written = new ArrayList<>();

    List<Path> written() {
        return written;
    }

    @Override
    public void save(ScoringResult result, ReportFiles files, Path file) {
        written.add(file);
    }
}
