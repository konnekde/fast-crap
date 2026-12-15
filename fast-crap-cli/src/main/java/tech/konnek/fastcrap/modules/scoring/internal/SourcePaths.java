package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.InvalidInput;

import java.nio.file.*;
import java.util.List;
import java.util.stream.*;

/** Finds where a source file a report names is on this machine: as named, else under a --sources root. */
final class SourcePaths {

    private final List<Path> roots;

    SourcePaths(List<Path> roots) {
        this.roots = List.copyOf(roots);
    }

    static String shown(Path file) {
        final Path working = Path.of("").toAbsolutePath().normalize();
        final Path shown = file.startsWith(working) ? working.relativize(file) : file;
        return shown.toString().replace('\\', '/');
    }

    Path resolve(Path named, Path report) throws InvalidInput {
        if (Files.isRegularFile(named)) {
            return named;
        }
        final int names = named.getNameCount();
        return roots.stream().map(root -> root.toAbsolutePath().normalize())
                .flatMap(root -> IntStream.range(0, names)
                        .mapToObj(dropped -> root.resolve(named.subpath(dropped, names))))
                .filter(Files::isRegularFile)
                .findFirst()
                .orElseThrow(() -> missing(named, report));
    }

    private InvalidInput missing(Path named, Path report) {
        final String text = "fast-crap: %s names %s, which does not exist".formatted(report, shown(named));
        if (roots.isEmpty()) {
            return new InvalidInput(text + "; give --sources <dir> when the tests ran elsewhere");
        }
        return new InvalidInput("%s here or under --sources %s".formatted(text,
                roots.stream().map(Path::toString).collect(Collectors.joining(", "))));
    }
}
