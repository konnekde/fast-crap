package tech.konnek.fastcrap.modules.cli;

import tech.konnek.fastcrap.modules.cli.internal.*;
import tech.konnek.fastcrap.modules.reports.ReportsFactory;
import tech.konnek.fastcrap.modules.scoring.ScoringFactory;

import java.time.Clock;

public final class FastCrapCommand {

    private static final String DEVELOPMENT_VERSION = "dev";

    private FastCrapCommand() {
    }

    public static void main(String[] args) {
        final String implemented = FastCrapCommand.class.getPackage().getImplementationVersion();
        final String version = implemented == null ? DEVELOPMENT_VERSION : implemented;
        Thread.setDefaultUncaughtExceptionHandler(new InternalErrorHandler(System.err::println, System::exit));
        System.exit(CommandRun.run(args, System.out, System.err, ScoringFactory.scoring(),
                ScoringFactory.sourceScoring(), ReportsFactory.reports(version, Clock.systemUTC())));
    }
}
