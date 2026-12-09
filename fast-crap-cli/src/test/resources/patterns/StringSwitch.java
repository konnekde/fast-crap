package com.example;

public final class StringSwitch {

    private StringSwitch() {
    }

    public static int stringSwitch(String s) {
        switch (s) {
            case "a":
                return 1;
            case "b":
                return 2;
            case "c":
                return 3;
            default:
                return 0;
        }
    }
}
