package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.scoring.CrapScoring;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;
import tech.konnek.fastcrap.modules.scoring.ScoringRequest;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.SourceScoring;
import tech.konnek.fastcrap.modules.scoring.SourceScoringRequest;

sealed interface ScoringTarget {

    ScoringResult score(CrapScoring bytecode, SourceScoring sources) throws InvalidInput;

    record FromBytecode(ScoringRequest request) implements ScoringTarget {

        @Override
        public ScoringResult score(CrapScoring bytecode, SourceScoring sources) throws InvalidInput {
            return bytecode.score(request);
        }
    }

    record FromReports(SourceScoringRequest request) implements ScoringTarget {

        @Override
        public ScoringResult score(CrapScoring bytecode, SourceScoring sources) throws InvalidInput {
            return sources.score(request);
        }
    }
}
