package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.List;
import java.util.Optional;

/** Reads the files of one coverage report; empty when the report is not of the format it reads. */
@FunctionalInterface
public interface CoverageReader {

    Optional<List<FileCoverage>> read(byte[] report) throws UnreadableReport;
}
