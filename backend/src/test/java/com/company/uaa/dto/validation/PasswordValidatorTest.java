package com.company.uaa.dto.validation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordValidatorTest {

    private PasswordValidator validator;

    @BeforeEach
    void setUp() {
        validator = new PasswordValidator();
    }

    @Test
    @DisplayName("Password length boundary tests: 11, 12, 128, 129 characters")
    void testBoundaryLengths() {
        String p11 = "a".repeat(11);
        String p12 = "a".repeat(12);
        String p128 = "a".repeat(128);
        String p129 = "a".repeat(129);

        assertFalse(validator.isValid(p11, null), "11 chars should be rejected");
        assertTrue(validator.isValid(p12, null), "12 chars should be accepted");
        assertTrue(validator.isValid(p128, null), "128 chars should be accepted");
        assertFalse(validator.isValid(p129, null), "129 chars should be rejected");
        assertFalse(validator.isValid(null, null), "null should be rejected");
    }
}
