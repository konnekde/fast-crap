package tech.konnek.fastcrap.modules.scoring;

import java.util.List;

public final class InvalidInput extends Exception {

    private static final long serialVersionUID = 1L;

    private final String[] warningLines;

    public InvalidInput(String userMessage) {
        this(userMessage, List.of());
    }

    public InvalidInput(String userMessage, List<String> warnings) {
        super(userMessage);
        this.warningLines = warnings.toArray(String[]::new);
    }

    public InvalidInput(String userMessage, Throwable cause) {
        super(userMessage, cause);
        this.warningLines = new String[0];
    }

    public List<String> warnings() {
        return List.of(warningLines);
    }
}
