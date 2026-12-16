package tech.konnek.fastcrap.modules.maven.internal;

import org.apache.maven.project.MavenProject;

import java.io.File;
import java.util.*;

record PluginSettings(MavenProject project, Double threshold, List<File> classesDirectories,
                      List<File> execFiles, List<File> coverageReports, List<File> sources, String missingCoverage,
                      String coverage, File htmlReport, File jsonReport, File xmlReport, List<String> includes,
                      List<String> excludes) {

    PluginSettings {
        classesDirectories = Optional.ofNullable(classesDirectories).orElse(List.of());
        execFiles = Optional.ofNullable(execFiles).orElse(List.of());
        coverageReports = Optional.ofNullable(coverageReports).orElse(List.of());
        sources = Optional.ofNullable(sources).orElse(List.of());
        includes = Optional.ofNullable(includes).orElse(List.of());
        excludes = Optional.ofNullable(excludes).orElse(List.of());
    }
}
