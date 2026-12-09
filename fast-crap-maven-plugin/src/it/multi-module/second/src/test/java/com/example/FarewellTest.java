package com.example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FarewellTest {

    @Test
    void says_bye() {
        assertEquals("bye", new Farewell().bye());
    }
}
