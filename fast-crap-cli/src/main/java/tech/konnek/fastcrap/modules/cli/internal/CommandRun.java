package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.reports.ReportNotWritten;
import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.RunMode;
import tech.konnek.fastcrap.modules.scoring.CrapScoring;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.SourceScoring;

import java.io.PrintStream;
import java.util.List;

public final class CommandRun {

    private static final String USAGE = """
            Usage: fast-crap --classes <dir or jar> --exec <file> --threshold <number>
                   fast-crap --coverage-report <file> --threshold <number>
              --classes <dir or jar>    compiled classes to score; repeatable
              --exec <file>             JaCoCo coverage file; repeatable, merged
              --coverage-report <file>  Clover XML, Cobertura XML or Istanbul JSON coverage report; \
            repeatable, counts added up
              --threshold <number>      CRAP score above which a method fails; required, above 0
              --html <file>             HTML report path; default target/reports/fast-crap/index.html
              --json <file>             JSON report path; not written unless named
              --xml <file>              crap4j XML report path; not written unless named
              --include <glob>          score only classes matching the glob; repeatable
              --exclude <glob>          leave classes matching the glob out; repeatable, wins over --include
              --coverage <kind>         instruction, line or branch; default instruction
              --help                    print this text
            Exit codes: 0 nothing above the threshold, 1 at least one above, 2 wrong input
            """;

    private CommandRun() {
    }

    public static int run(String[] args, PrintStream out, PrintStream err, CrapScoring scoring,
                          SourceScoring sourceScoring, Reports reports) {
        if (List.of(args).contains("--help")) {
            out.print(USAGE);
            return 0;
        }
        try {
            final Arguments arguments = Arguments.parse(args);
            final ScoringResult result = arguments.target().score(scoring, sourceScoring);
            result.warnings().forEach(err::println);
            reports.consoleLines(result, arguments.files(), RunMode.GATE).forEach(out::println);
            reports.write(result, arguments.files());
            return result.summary().aboveThreshold() > 0 ? 1 : 0;
        } catch (UsageException e) {
            if (e.getMessage() != null) {
                err.println(e.getMessage());
            }
            err.print(USAGE);
            return 2;
        } catch (InvalidInput e) {
            e.warnings().forEach(err::println);
            err.println(e.getMessage());
            return 2;
        } catch (ReportNotWritten e) {
            err.println(e.getMessage());
            return 2;
        } catch (RuntimeException e) {
            err.println("fast-crap: internal error: " + e);
            return 2;
        }
    }
}
