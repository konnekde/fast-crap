package tech.konnek.fastcrap.modules.scoring;

public final class InvalidInput extends Exception {

    private static final long serialVersionUID = 1L;

    public InvalidInput(String userMessage) {
        super(userMessage);
    }
}
