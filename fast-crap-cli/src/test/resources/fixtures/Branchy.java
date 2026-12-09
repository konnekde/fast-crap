package com.example;

public final class Branchy {

    private Branchy() {
    }

    public static int oneBranchRan(int a) {
        if (a > 0) {
            return 1;
        }
        return -1;
    }
}
