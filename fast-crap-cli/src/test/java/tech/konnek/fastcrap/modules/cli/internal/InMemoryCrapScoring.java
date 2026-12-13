package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.scoring.*;

import java.util.*;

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
