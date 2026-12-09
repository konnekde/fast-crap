package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import java.io.IOException;
import java.nio.file.Path;

/** Port: one report file format. Declared here, implemented in the adapter packages. */
public interface ReportFile {

    void save(ScoringResult result, ReportFiles files, Path file) throws IOException;
}
