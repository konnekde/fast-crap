package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.scoring.InvalidInput;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.SourceScoring;
import tech.konnek.fastcrap.modules.scoring.SourceScoringRequest;

import java.util.ArrayList;
import java.util.List;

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
