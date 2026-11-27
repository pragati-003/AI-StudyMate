package com.studymate.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class GeminiConfigTest {

    @Test
    void normalizesValidBaseUrl() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta",
            GeminiConfig.normalizeAndValidateBaseUrl("  https://generativelanguage.googleapis.com/v1beta/  ")
        );
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta",
            GeminiConfig.normalizeAndValidateBaseUrl("")
        );
        assertNotNull(new GeminiConfig().geminiRestClient("https://generativelanguage.googleapis.com/v1beta"));
    }

    @Test
    void rejectsCurlCommandAsBaseUrl() {
        assertThrows(
            IllegalStateException.class,
            () -> GeminiConfig.normalizeAndValidateBaseUrl("curl \"https://generativelanguage.googleapis.com/v1beta\"")
        );
    }
}
