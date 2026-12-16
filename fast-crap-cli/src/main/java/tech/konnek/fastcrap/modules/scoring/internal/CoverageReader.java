package tech.konnek.fastcrap.modules.scoring.internal;

import java.nio.file.Path;
import java.util.*;

/**
 * Reads the files of one coverage report; empty when the report is not of the format it reads. A relative path the
 * report names is resolved against {@code base}.
 */
public interface CoverageReader {

    Optional<CoverageFiles> read(byte[] report, Path base) throws UnreadableReport;
}
