package tech.konnek.fastcrap.modules.scoring.internal;

import java.nio.file.Path;
import java.util.*;

final class CoverageSet {

    private final Map<Path, FileCoverage> files = new LinkedHashMap<>();

    void add(List<FileCoverage> found) {
        for (FileCoverage file : found) {
            files.merge(file.file(), file, CoverageSet::sum);
        }
    }

    Collection<FileCoverage> files() {
        return files.values();
    }

    private static FileCoverage sum(FileCoverage first, FileCoverage second) {
        return new FileCoverage(first.file(), added(first.statements(), second.statements()),
                added(first.calls(), second.calls()));
    }

    private static List<Count> added(List<Count> first, List<Count> second) {
        final Map<Position, Long> hits = new TreeMap<>();
        first.forEach(count -> hits.merge(count.at(), count.hits(), Long::sum));
        second.forEach(count -> hits.merge(count.at(), count.hits(), Long::sum));
        return Count.of(hits);
    }
}
