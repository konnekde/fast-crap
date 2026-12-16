package tech.konnek.fastcrap.modules.scoring.internal;

import java.nio.file.Path;
import java.util.*;

/** Reads a report with the first format that recognises it. */
public final class CoverageReaders implements CoverageReader {

    private final List<CoverageReader> formats;

    public CoverageReaders(List<CoverageReader> formats) {
        this.formats = List.copyOf(formats);
    }

    @Override
    public Optional<CoverageFiles> read(byte[] report, Path base) throws UnreadableReport {
        for (CoverageReader format : formats) {
            final Optional<CoverageFiles> files = format.read(report, base);
            if (files.isPresent()) {
                return files;
            }
        }
        return Optional.empty();
    }
}
