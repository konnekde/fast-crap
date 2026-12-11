package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.ReportNotWritten;
import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.RunMode;
import tech.konnek.fastcrap.modules.scoring.MethodId;
import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

public final class FileReports implements Reports {

    // U+0001 in "m<U+0001>x", or a lone surrogate: a character XML 1.0 or UTF-8 cannot hold
    private static final Pattern UNWRITABLE =
            Pattern.compile("[^\\t\\n\\r\\u0020-\\uD7FF\\uE000-\\uFFFD\\x{10000}-\\x{10FFFF}]");

    private static final String REPLACEMENT = Character.toString(0xFFFD);

    private final ConsoleSummary console;

    private final ReportFile html;

    private final ReportFile json;

    private final ReportFile xml;

    public FileReports(ConsoleSummary console, ReportFile html, ReportFile json, ReportFile xml) {
        this.console = console;
        this.html = html;
        this.json = json;
        this.xml = xml;
    }

    @Override
    public List<String> consoleLines(ScoringResult result, ReportFiles files, RunMode mode) {
        return console.lines(result, files, mode);
    }

    @Override
    public void write(ScoringResult result, ReportFiles files) throws ReportNotWritten {
        final ScoringResult writable = writable(result);
        write(html, writable, files, files.html());
        write(json, writable, files, files.json());
        write(xml, writable, files, files.xml());
    }

    private static ScoringResult writable(ScoringResult result) {
        return new ScoringResult(result.scores().stream().map(FileReports::writable).toList(), result.summary(),
                result.warnings());
    }

    private static MethodScore writable(MethodScore score) {
        final MethodId id = score.id();
        return new MethodScore(new MethodId(writable(id.className()), writable(id.methodName()),
                writable(id.descriptor()), writable(id.displayName()), writable(id.file())), score.complexity(),
                score.coverage(), score.crap(), score.crapLoad(), score.aboveThreshold());
    }

    private static String writable(String name) {
        return UNWRITABLE.matcher(name).replaceAll(REPLACEMENT);
    }

    private static void write(ReportFile format, ScoringResult result, ReportFiles files, Optional<Path> file)
            throws ReportNotWritten {
        if (file.isPresent()) {
            try {
                createParentOf(file.get());
                format.save(result, files, file.get());
            } catch (IOException e) {
                throw new ReportNotWritten(file.get(), e);
            }
        }
    }

    private static void createParentOf(Path file) throws IOException {
        final Path directory = file.toAbsolutePath().getParent();
        if (directory != null) {
            Files.createDirectories(directory);
        }
    }
}
