package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.*;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.service.impl.SlugValidatorServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SlugValidatorTest {

    private final SlugValidatorService validator = new SlugValidatorServiceImpl();

    @ParameterizedTest
    @ValueSource(strings = {"app", "my-app", "app-123", "company-saas-v2", "abc"})
    @DisplayName("Valid slugs pass validation")
    void testValidSlugs(String slug) {
        assertTrue(validator.isValid(slug));
        assertDoesNotThrow(() -> validator.validate(slug));
    }

    @ParameterizedTest
    @ValueSource(strings = {"platform", "admin", "api", ".well-known"})
    @DisplayName("Reserved slugs are rejected")
    void testReservedSlugs(String slug) {
        assertFalse(validator.isValid(slug));
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(slug));
        assertEquals(ErrorCode.INVALID_SLUG, ex.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "ab",
                "-app",
                "app-",
                "my--app",
                "My-App",
                "app_name",
                "app.name",
                "app@name"
            })
    @DisplayName("Invalid slug formats are rejected")
    void testInvalidSlugFormats(String slug) {
        assertFalse(validator.isValid(slug));
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(slug));
        assertEquals(ErrorCode.INVALID_SLUG, ex.getErrorCode());
    }

    @Test
    @DisplayName("Slug with length over 63 characters is rejected")
    void testTooLongSlug() {
        String longSlug = "a".repeat(64);
        assertFalse(validator.isValid(longSlug));
        assertThrows(ApiException.class, () -> validator.validate(longSlug));
    }

    @Test
    @DisplayName("Null slug is rejected")
    void testNullSlug() {
        assertFalse(validator.isValid(null));
        assertThrows(ApiException.class, () -> validator.validate(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"swagger-ui", "actuator", "v3", "problems"})
    @DisplayName("New reserved slugs are rejected")
    void newReservedSlugsAreRejected(String slug) {
        assertFalse(validator.isValid(slug));
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(slug));
        assertEquals(ErrorCode.INVALID_SLUG, ex.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"v1", "v2", "v10", "V1"})
    @DisplayName("Version-like slugs are rejected as reserved")
    void testVersionLikeSlugsAreRejected(String slug) {
        assertFalse(validator.isValid(slug));
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(slug));
        assertEquals(ErrorCode.INVALID_SLUG, ex.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"v1app", "vone", "version"})
    @DisplayName("Slugs starting with v that are not pure version numbers are valid")
    void testSlugsStartingWithVAreValid(String slug) {
        assertTrue(validator.isValid(slug));
        assertDoesNotThrow(() -> validator.validate(slug));
    }
}
