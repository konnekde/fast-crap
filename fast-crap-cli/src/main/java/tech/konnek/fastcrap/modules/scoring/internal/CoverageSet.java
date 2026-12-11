package tech.konnek.fastcrap.modules.scoring.internal;

import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class CoverageSet {

    private final Map<Path, FileCoverage> files = new LinkedHashMap<>();

    private final Map<Path, Path> reports = new LinkedHashMap<>();

    void add(Path report, List<FileCoverage> found) {
        for (FileCoverage file : found) {
            files.merge(file.file(), file, CoverageSet::sum);
            reports.putIfAbsent(file.file(), report);
        }
    }

    Collection<FileCoverage> files() {
        return files.values();
    }

    Path reportOf(FileCoverage file) {
        return reports.get(file.file());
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
