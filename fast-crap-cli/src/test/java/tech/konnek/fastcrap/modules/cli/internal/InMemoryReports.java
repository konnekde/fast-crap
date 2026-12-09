package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.ReportNotWritten;
import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.RunMode;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

class InMemoryReports implements Reports {

    private final List<String> lines;

    private final Optional<ReportNotWritten> failure;

    private final List<ReportFiles> written = new ArrayList<>();

    InMemoryReports(List<String> lines) {
        this(lines, Optional.empty());
    }

    InMemoryReports(List<String> lines, ReportNotWritten failure) {
        this(lines, Optional.of(failure));
    }

    private InMemoryReports(List<String> lines, Optional<ReportNotWritten> failure) {
        this.lines = lines;
        this.failure = failure;
    }

    List<ReportFiles> written() {
        return written;
    }

    @Override
    public List<String> consoleLines(ScoringResult result, ReportFiles files, RunMode mode) {
        return lines;
    }

    @Override
    public void write(ScoringResult result, ReportFiles files) throws ReportNotWritten {
        if (failure.isPresent()) {
            throw failure.get();
        }
        written.add(files);
    }
}
