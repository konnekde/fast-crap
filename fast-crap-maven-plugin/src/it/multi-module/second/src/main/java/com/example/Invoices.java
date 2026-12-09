package com.example;

public class Invoices {

    public int total(int lines) {
        int total = 0;
        if (lines > 1) {
            total += 1;
        }
        if (lines > 2) {
            total += 2;
        }
        if (lines > 3) {
            total += 3;
        }
        if (lines > 4) {
            total += 4;
        }
        if (lines > 5) {
            total += 5;
        }
        return total;
    }
}
