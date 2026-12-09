package com.example;

public final class SwitchOnMode {

    private SwitchOnMode() {
    }

    public static int pick(Mode mode) {
        switch (mode) {
            case ON:
                return 1;
            case OFF:
                return 2;
            default:
                return 0;
        }
    }
}
