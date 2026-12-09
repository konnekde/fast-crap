package com.example;

public interface Ranked {

    static int low() {
        return 1;
    }

    static int middle(int a) {
        int r = 0;
        if (a == 1) {
            r++;
        }
        if (a == 2) {
            r++;
        }
        return r;
    }

    static int high(int a) {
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
        return r;
    }
}
