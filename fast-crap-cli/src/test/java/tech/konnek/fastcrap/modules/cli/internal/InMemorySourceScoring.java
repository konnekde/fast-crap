package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.scoring.*;

import java.util.*;

class InMemorySourceScoring implements SourceScoring {

    private final InMemoryCrapScoring.Outcome outcome;

    private final List<SourceScoringRequest> requests = new ArrayList<>();

    InMemorySourceScoring(ScoringResult result) {
        this(() -> result);
    }

    InMemorySourceScoring(InMemoryCrapScoring.Outcome outcome) {
        this.outcome = outcome;
    }

    List<SourceScoringRequest> requests() {
        return requests;
    }

    @Override
    public ScoringResult score(SourceScoringRequest request) throws InvalidInput {
        requests.add(request);
        return outcome.get();
    }
}
