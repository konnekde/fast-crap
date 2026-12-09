package com.example;

public final class Crapped {

    private Crapped() {
    }

    public static int ranOnce(int a) {
        return a + 1;
    }

    public static int neverRun(int a) {
        return a + 2;
    }

    public static int fiveBranches(int a) {
        int r = 0;
        if (a == 1) {
            r++;
        }
        if (a == 2) {
            r++;
        }
        if (a == 3) {
            r++;
        }
        if (a == 4) {
            r++;
        }
        return r;
    }

    public static int twelveBranches(int a) {
        int r = 0;
        if (a == 1) {
            r++;
        }
        if (a == 2) {
            r++;
        }
        if (a == 3) {
            r++;
        }
        if (a == 4) {
            r++;
        }
        if (a == 5) {
            r++;
        }
        if (a == 6) {
            r++;
        }
        if (a == 7) {
            r++;
        }
        if (a == 8) {
            r++;
        }
        if (a == 9) {
            r++;
        }
        if (a == 10) {
            r++;
        }
        if (a == 11) {
            r++;
        }
        return r;
    }
}
