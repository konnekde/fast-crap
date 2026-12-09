package com.example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CalcTest {

    @Test
    void a_positive_value_has_the_sign_one() {
        assertEquals(1, new Calc().sign(1));
    }
}
