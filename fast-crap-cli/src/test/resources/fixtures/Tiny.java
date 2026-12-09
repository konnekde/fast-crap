package com.example;

public final class Tiny {

    private Tiny() {
    }

    public static int ranOnce(int a) {
        return a + 1;
    }

    public static int neverRun(int a) {
        return a + 2;
    }
}
