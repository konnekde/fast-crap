package tech.konnek.fastcrap.modules.reports;

import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import java.util.List;

public interface Reports {

    List<String> consoleLines(ScoringResult result, ReportFiles files, RunMode mode);

    void write(ScoringResult result, ReportFiles files) throws ReportNotWritten;
}
