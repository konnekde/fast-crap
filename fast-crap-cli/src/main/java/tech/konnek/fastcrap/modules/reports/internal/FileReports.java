package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.ReportNotWritten;
import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.RunMode;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class FileReports implements Reports {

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
        write(html, result, files, files.html());
        write(json, result, files, files.json());
        write(xml, result, files, files.xml());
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
