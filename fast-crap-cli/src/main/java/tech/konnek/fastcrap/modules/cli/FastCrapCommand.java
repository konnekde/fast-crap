package tech.konnek.fastcrap.modules.cli;

import tech.konnek.fastcrap.modules.cli.internal.CommandRun;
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
        System.exit(CommandRun.run(args, System.out, System.err, ScoringFactory.scoring(),
                ScoringFactory.sourceScoring(), ReportsFactory.reports(version, Clock.systemUTC())));
    }
}
