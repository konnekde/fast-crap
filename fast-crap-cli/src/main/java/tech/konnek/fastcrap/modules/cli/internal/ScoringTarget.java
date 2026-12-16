package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.scoring.*;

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
