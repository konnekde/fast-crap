package tech.konnek.fastcrap.modules.scoring.internal;

import java.nio.file.Path;
import java.util.List;

public record FileCoverage(Path file, List<Count> statements, List<Count> calls, List<Branch> branches) {

    public FileCoverage {
        statements = List.copyOf(statements);
        calls = List.copyOf(calls);
        branches = List.copyOf(branches);
    }
}
