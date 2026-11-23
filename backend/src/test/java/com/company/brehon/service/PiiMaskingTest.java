package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PiiMaskingTest {

    @Test
    @DisplayName("Should mask valid email properly")
    void testMaskValidEmail() {
        assertEquals("k***@test.local", PiiMasking.maskEmail("kaan@test.local"));
    }

    @Test
    @DisplayName("Should mask null or invalid email inputs to ***")
    void testMaskInvalidEmails() {
        assertEquals("***", PiiMasking.maskEmail(null));
        assertEquals("***", PiiMasking.maskEmail(""));
        assertEquals("***", PiiMasking.maskEmail("@test.local"));
        assertEquals("***", PiiMasking.maskEmail("kaan@"));
    }
}
