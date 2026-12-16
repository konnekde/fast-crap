package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.InvalidInput;

import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** Finds where a source file a report names is on this machine: as named, else under a --sources root. */
final class SourcePaths {

    private final Path base;

    private final List<Path> roots;

    SourcePaths(Path base, List<Path> roots) {
        this.base = base;
        this.roots = List.copyOf(roots);
    }

    String shown(Path file) {
        final Path shown = file.startsWith(base) ? base.relativize(file) : file;
        return shown.toString().replace('\\', '/');
    }

    Optional<Path> find(Path named) {
        if (Files.isRegularFile(named)) {
            return Optional.of(named);
        }
        final int names = named.getNameCount();
        return roots.stream().map(root -> base.resolve(root).normalize())
                .flatMap(root -> IntStream.range(0, names)
                        .mapToObj(dropped -> root.resolve(named.subpath(dropped, names))))
                .filter(Files::isRegularFile)
                .findFirst();
    }

    InvalidInput missing(Path named, Path report) {
        final String text = "fast-crap: %s names %s, which does not exist".formatted(report, shown(named));
        if (roots.isEmpty()) {
            return new InvalidInput(text + "; give --sources <dir> when the tests ran elsewhere");
        }
        return new InvalidInput("%s here or under --sources %s".formatted(text,
                roots.stream().map(Path::toString).collect(Collectors.joining(", "))));
    }
}
