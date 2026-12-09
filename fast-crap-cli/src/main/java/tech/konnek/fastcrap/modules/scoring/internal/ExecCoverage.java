package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.InvalidInput;

import org.jacoco.core.analysis.Analyzer;
import org.jacoco.core.analysis.IClassCoverage;
import org.jacoco.core.data.ExecutionDataStore;
import org.jacoco.core.tools.ExecFileLoader;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

final class ExecCoverage {

    private static final String PREFIX = "fast-crap: ";

    private final ExecutionDataStore store;

    private final List<Path> execFiles;

    private ExecCoverage(ExecutionDataStore store, List<Path> execFiles) {
        this.store = store;
        this.execFiles = execFiles;
    }

    static ExecCoverage load(List<Path> execFiles) throws InvalidInput {
        final ExecFileLoader loader = new ExecFileLoader();
        try {
            for (final Path file : execFiles) {
                if (!Files.exists(file)) {
                    throw new InvalidInput("fast-crap: no coverage file at " + file);
                }
                if (Files.size(file) == 0) {
                    throw new InvalidInput(PREFIX + file + " is empty; run the tests again, then fast-crap");
                }
                try {
                    loader.load(file.toFile());
                } catch (IOException e) {
                    throw new InvalidInput(PREFIX + file + " is not a JaCoCo coverage file this release reads ("
                            + e.getMessage() + ")");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new ExecCoverage(loader.getExecutionDataStore(), execFiles);
    }

    Analysis analyze(List<ClassFile> classes) throws InvalidInput {
        final Map<String, IClassCoverage> byClass = new HashMap<>();
        final Set<String> loaded = new HashSet<>();
        final Set<String> stale = new TreeSet<>();
        final Analyzer analyzer = new Analyzer(store, coverage -> {
            final String name = coverage.getName().replace('/', '.');
            byClass.put(name, coverage);
            if (store.get(coverage.getId()) != null) {
                loaded.add(name);
            }
            if (coverage.isNoMatch()) {
                stale.add(name);
            }
        });
        try {
            for (final ClassFile file : classes) {
                analyzer.analyzeClass(file.bytes(), file.location());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!stale.isEmpty()) {
            throw new InvalidInput(staleMessage(stale));
        }
        return new Analysis(byClass, loaded);
    }

    private String staleMessage(Set<String> stale) {
        final String files = execFiles.stream().map(Path::toString).collect(Collectors.joining(", "));
        final int more = stale.size() - 1;
        final String others = more == 0 ? "" : " (and " + more + " more class" + (more == 1 ? "" : "es") + ")";
        return PREFIX + files + (execFiles.size() == 1 ? " was" : " were") + " recorded against a different "
                + "build of " + stale.iterator().next() + others + "; run the tests again, then fast-crap";
    }
}
