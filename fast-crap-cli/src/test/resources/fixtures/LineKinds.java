package com.example;

public final class LineKinds {

    private LineKinds() {
    }

    public static int partlyCoveredLine(boolean a, int b, int c) {
        if (a) {
            b = b + 1;
        } else {
            c = c + 1;
        }
        return a ? b : c;
    }
}
