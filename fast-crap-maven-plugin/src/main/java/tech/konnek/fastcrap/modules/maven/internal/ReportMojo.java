package tech.konnek.fastcrap.modules.maven.internal;

import tech.konnek.fastcrap.modules.reports.*;
import tech.konnek.fastcrap.modules.scoring.*;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.*;
import org.apache.maven.reporting.*;

import java.io.File;
import java.time.Clock;
import java.util.*;

@Mojo(name = "report", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true)
public class ReportMojo extends AbstractMavenReport {

    @Parameter(property = "fastcrap.threshold", required = true)
    private Double threshold;

    @Parameter
    private List<File> classesDirectories;

    @Parameter
    private List<File> execFiles;

    @Parameter
    private List<File> coverageReports;

    @Parameter
    private List<File> sources;

    @Parameter(property = "fastcrap.missingCoverage", defaultValue = "uncovered")
    private String missingCoverage;

    @Parameter(property = "fastcrap.coverage", defaultValue = "instruction")
    private String coverage;

    @Parameter
    private File jsonReport;

    @Parameter
    private File xmlReport;

    @Parameter
    private List<String> includes;

    @Parameter
    private List<String> excludes;

    @Override
    public String getOutputName() {
        return "fast-crap/index";
    }

    @Override
    public String getName(Locale locale) {
        return "fast-crap";
    }

    @Override
    public String getDescription(Locale locale) {
        return "CRAP scores of every method";
    }

    @Override
    public boolean isExternalReport() {
        return true;
    }

    @Override
    public boolean canGenerateReport() throws MavenReportException {
        try {
            return PluginRun.hasClassesToScore(settings());
        } catch (MojoExecutionException e) {
            throw new MavenReportException(e.getMessage(), e);
        }
    }

    @Override
    protected void executeReport(Locale locale) throws MavenReportException {
        final PluginSettings settings = settings();
        final MavenReportException failed;
        try {
            final Optional<ScoringResult> scored = PluginRun.score(settings, ScoringFactory.scoring(),
                    ScoringFactory.sourceScoring(), getLog());
            if (scored.isEmpty()) {
                return;
            }
            final Reports reports = ReportsFactory.reports(PluginRun.version(), Clock.systemDefaultZone());
            PluginRun.publish(settings, reports, scored.get(), RunMode.REPORT_ONLY, getLog());
            return;
        } catch (MojoExecutionException e) {
            failed = new MavenReportException(e.getMessage());
        }
        throw failed;
    }

    private PluginSettings settings() {
        final File html = new File(getReportOutputDirectory(), getOutputName() + ".html");
        return new PluginSettings(project, threshold, classesDirectories, execFiles, coverageReports, sources,
                missingCoverage, coverage, html, jsonReport, xmlReport, includes, excludes);
    }
}
