package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.List;
import java.util.Optional;

/** Reads a report with the first format that recognises it. */
public final class CoverageReaders implements CoverageReader {

    private final List<CoverageReader> formats;

    public CoverageReaders(List<CoverageReader> formats) {
        this.formats = List.copyOf(formats);
    }

    @Override
    public Optional<List<FileCoverage>> read(byte[] report) throws UnreadableReport {
        for (CoverageReader format : formats) {
            final Optional<List<FileCoverage>> files = format.read(report);
            if (files.isPresent()) {
                return files;
            }
        }
        return Optional.empty();
    }
}
