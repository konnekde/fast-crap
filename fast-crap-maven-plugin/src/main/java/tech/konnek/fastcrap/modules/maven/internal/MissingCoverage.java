package tech.konnek.fastcrap.modules.maven.internal;

import org.apache.maven.plugin.MojoExecutionException;

import java.util.*;

enum MissingCoverage {
    UNCOVERED,
    SKIP;

    static MissingCoverage parse(String value) throws MojoExecutionException {
        final String name = value.toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(known -> known.name().equals(name)).findFirst().orElseThrow(
                () -> new MojoExecutionException(
                        "fast-crap: missingCoverage must be uncovered or skip, got '" + value + "'"));
    }
}
