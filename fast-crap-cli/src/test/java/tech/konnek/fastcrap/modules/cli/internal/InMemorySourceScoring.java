package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.scoring.*;

import java.util.*;

class InMemorySourceScoring implements SourceScoring {

    private final InMemoryCrapScoring.Outcome outcome;

    private final List<SourceScoringRequest> received = new ArrayList<>();

    InMemorySourceScoring(ScoringResult result) {
        this(() -> result);
    }

    InMemorySourceScoring(InMemoryCrapScoring.Outcome outcome) {
        this.outcome = outcome;
    }

    List<SourceScoringRequest> requests() {
        return received;
    }

    @Override
    public ScoringResult score(SourceScoringRequest request) throws InvalidInput {
        received.add(request);
        return outcome.get();
    }
}
