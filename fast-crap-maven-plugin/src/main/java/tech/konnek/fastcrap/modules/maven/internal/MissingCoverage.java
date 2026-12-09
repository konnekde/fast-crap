package tech.konnek.fastcrap.modules.maven.internal;

import org.apache.maven.plugin.MojoExecutionException;

import java.util.Locale;

enum MissingCoverage {
    UNCOVERED,
    SKIP;

    static MissingCoverage parse(String value) throws MojoExecutionException {
        try {
            return valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new MojoExecutionException(
                    "fast-crap: missingCoverage must be uncovered or skip, got '" + value + "'", e);
        }
    }
}
