package tech.konnek.fastcrap.modules.maven.internal;

import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.ReportsFactory;
import tech.konnek.fastcrap.modules.reports.RunMode;
import tech.konnek.fastcrap.modules.scoring.ScoringFactory;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.reporting.AbstractMavenReport;
import org.apache.maven.reporting.MavenReportException;

import java.io.File;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Mojo(name = "report", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true)
public class ReportMojo extends AbstractMavenReport {

    @Parameter(property = "fastcrap.threshold", required = true)
    private Double threshold;

    @Parameter
    private List<File> classesDirectories;

    @Parameter
    private List<File> execFiles;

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
        try {
            final Optional<ScoringResult> scored = PluginRun.score(settings, ScoringFactory.scoring(), getLog());
            if (scored.isEmpty()) {
                return;
            }
            final Reports reports = ReportsFactory.reports(PluginRun.version(), Clock.systemDefaultZone());
            PluginRun.publish(settings, reports, scored.get(), RunMode.REPORT_ONLY, getLog());
        } catch (MojoExecutionException e) {
            throw new MavenReportException(e.getMessage());
        }
    }

    private PluginSettings settings() {
        final File html = new File(getReportOutputDirectory(), getOutputName() + ".html");
        return new PluginSettings(project, threshold, classesDirectories, execFiles, missingCoverage, coverage,
                html, jsonReport, xmlReport, includes, excludes);
    }
}
