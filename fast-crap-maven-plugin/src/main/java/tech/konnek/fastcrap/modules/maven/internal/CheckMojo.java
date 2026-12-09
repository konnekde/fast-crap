package tech.konnek.fastcrap.modules.maven.internal;

import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.ReportsFactory;
import tech.konnek.fastcrap.modules.reports.RunMode;
import tech.konnek.fastcrap.modules.scoring.ScoringFactory;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

import java.io.File;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

@Mojo(name = "check", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true)
public class CheckMojo extends AbstractMojo {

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

    @Parameter(defaultValue = "${project.build.directory}/reports/fast-crap/index.html")
    private File htmlReport;

    @Parameter
    private File jsonReport;

    @Parameter
    private File xmlReport;

    @Parameter
    private List<String> includes;

    @Parameter
    private List<String> excludes;

    @Parameter(defaultValue = "${project}", readonly = true)
    private MavenProject project;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        final PluginSettings settings = new PluginSettings(project, threshold, classesDirectories, execFiles,
                missingCoverage, coverage, htmlReport, jsonReport, xmlReport, includes, excludes);
        final Optional<ScoringResult> scored = PluginRun.score(settings, ScoringFactory.scoring(), getLog());
        if (scored.isEmpty()) {
            return;
        }
        final ScoringResult result = scored.get();
        final Reports reports = ReportsFactory.reports(PluginRun.version(), Clock.systemDefaultZone());
        final List<String> lines = PluginRun.publish(settings, reports, result, RunMode.GATE, getLog());
        if (result.summary().aboveThreshold() > 0) {
            throw new MojoFailureException(lines.get(lines.size() - 1));
        }
    }
}
