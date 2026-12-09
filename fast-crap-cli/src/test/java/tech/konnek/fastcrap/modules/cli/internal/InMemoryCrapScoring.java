package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.scoring.CrapScoring;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;
import tech.konnek.fastcrap.modules.scoring.ScoringRequest;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import java.util.ArrayList;
import java.util.List;

class InMemoryCrapScoring implements CrapScoring {

    @FunctionalInterface
    interface Outcome {

        ScoringResult get() throws InvalidInput;
    }

    private final Outcome outcome;

    private final List<ScoringRequest> requests = new ArrayList<>();

    InMemoryCrapScoring(ScoringResult result) {
        this(() -> result);
    }

    InMemoryCrapScoring(Outcome outcome) {
        this.outcome = outcome;
    }

    List<ScoringRequest> requests() {
        return requests;
    }

    @Override
    public ScoringResult score(ScoringRequest request) throws InvalidInput {
        requests.add(request);
        return outcome.get();
    }
}
