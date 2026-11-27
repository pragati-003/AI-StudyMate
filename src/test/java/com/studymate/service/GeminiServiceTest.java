package com.studymate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.studymate.dto.GenerateStudyRequest;
import com.studymate.dto.GenerateStudyResponse;
import com.studymate.exception.AiGenerationException;
import com.studymate.exception.BadRequestException;
import com.studymate.exception.ConfigurationException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

class GeminiServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private RestClient createNoOpRestClient() {
        return RestClient.builder()
            .baseUrl("https://example.test/v1beta")
            .requestFactory(new SimpleClientHttpRequestFactory())
            .build();
    }

    @Test
    void missingApiKeyThrowsConfigurationExceptionOnlyWhenGenerating() {
        GeminiService service = new GeminiService(createNoOpRestClient(), objectMapper, "", "gemini-2.5-flash");

        GenerateStudyRequest request = new GenerateStudyRequest(
            "Databases",
            "Normalization reduces redundancy and improves data integrity across relational tables."
        );

        assertThrows(ConfigurationException.class, () -> service.generateStudyMaterial(request));
    }

    @Test
    void generatesSummaryAndTenFlashcardsFromGeminiResponse() {
        RestClient.Builder builder = RestClient.builder()
            .baseUrl("https://example.test/v1beta")
            .requestFactory(new SimpleClientHttpRequestFactory());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiService service = new GeminiService(builder.build(), objectMapper, "test-key", "gemini-2.5-flash");

        String innerJson = """
            {
              "summary": "Relational normalization organizes tables to minimize redundancy and anomalies.",
              "flashcards": [
                {"question": "Q1?", "answer": "A1"},
                {"question": "Q2?", "answer": "A2"},
                {"question": "Q3?", "answer": "A3"},
                {"question": "Q4?", "answer": "A4"},
                {"question": "Q5?", "answer": "A5"},
                {"question": "Q6?", "answer": "A6"},
                {"question": "Q7?", "answer": "A7"},
                {"question": "Q8?", "answer": "A8"},
                {"question": "Q9?", "answer": "A9"},
                {"question": "Q10?", "answer": "A10"}
              ]
            }
            """;

        var root = objectMapper.createObjectNode();
        root.putArray("candidates")
            .addObject()
            .putObject("content")
            .putArray("parts")
            .addObject()
            .put("text", innerJson);
        String geminiEnvelope = objectMapper.writeValueAsString(root);

        server.expect(requestTo("https://example.test/v1beta/models/gemini-2.5-flash:generateContent"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("x-goog-api-key", "test-key"))
            .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        GenerateStudyResponse response = service.generateStudyMaterial(new GenerateStudyRequest(
            "Database Normalization",
            "First, second, and third normal forms remove repeating groups and transitive dependencies."
        ));

        assertEquals("Database Normalization", response.title());
        assertEquals(10, response.flashcards().size());
        assertEquals("Q1?", response.flashcards().get(0).question());
        server.verify();
    }

    @Test
    void rejectsMalformedJsonAndWrongFlashcardCount() {
        GeminiService service = new GeminiService(createNoOpRestClient(), objectMapper, "test-key", "gemini-2.5-flash");

        var malformedRoot = objectMapper.createObjectNode();
        malformedRoot.putArray("candidates")
            .addObject()
            .putObject("content")
            .putArray("parts")
            .addObject()
            .put("text", "{not valid json");

        assertThrows(
            AiGenerationException.class,
            () -> service.parseAndValidateGeminiResponse("Topic", objectMapper.writeValueAsString(malformedRoot))
        );

        var wrongCountRoot = objectMapper.createObjectNode();
        wrongCountRoot.putArray("candidates")
            .addObject()
            .putObject("content")
            .putArray("parts")
            .addObject()
            .put("text", "{\"summary\":\"Valid\",\"flashcards\":[{\"question\":\"Q1\",\"answer\":\"A1\"}]}");

        assertThrows(
            AiGenerationException.class,
            () -> service.parseAndValidateGeminiResponse("Topic", objectMapper.writeValueAsString(wrongCountRoot))
        );
    }

    @Test
    void rejectsTooShortNotes() {
        GeminiService service = new GeminiService(createNoOpRestClient(), objectMapper, "test-key", "gemini-2.5-flash");

        assertThrows(
            BadRequestException.class,
            () -> service.generateStudyMaterial(new GenerateStudyRequest("Topic", "Too short"))
        );
    }

    @Test
    void stripsModelsPrefixAndPreservesUpstreamStatusAndSanitizedMessage() {
        RestClient.Builder builder = RestClient.builder()
            .baseUrl("https://example.test/v1beta")
            .requestFactory(new SimpleClientHttpRequestFactory());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String secretKey = "test-api-key-not-a-real-secret";
        GeminiService service = new GeminiService(builder.build(), objectMapper, secretKey, "models/gemini-4-hydrogen");

        server.expect(requestTo("https://example.test/v1beta/models/gemini-4-hydrogen:generateContent"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("x-goog-api-key", secretKey))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"code\":503,\"message\":\"Model overloaded for key " + secretKey + "\",\"status\":\"UNAVAILABLE\"}}"));

        AiGenerationException ex503 = assertThrows(
            AiGenerationException.class,
            () -> service.generateStudyMaterial(new GenerateStudyRequest("Topic", "Enough study notes content for testing upstream error."))
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex503.getHttpStatus());
        assertTrue(ex503.getMessage().contains("[UNAVAILABLE]"));
        assertFalse(ex503.getMessage().contains(secretKey));
        server.verify();

        server.reset();
        server.expect(requestTo("https://example.test/v1beta/models/gemini-4-hydrogen:generateContent"))
            .andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"code\":404,\"message\":\"Model not found\",\"status\":\"NOT_FOUND\"}}"));

        AiGenerationException ex404 = assertThrows(
            AiGenerationException.class,
            () -> service.generateStudyMaterial(new GenerateStudyRequest("Topic", "Enough study notes content for testing 404."))
        );
        assertEquals(HttpStatus.BAD_GATEWAY, ex404.getHttpStatus());
        assertTrue(ex404.getMessage().contains("HTTP 404"));
        server.verify();

        server.reset();
        server.expect(requestTo("https://example.test/v1beta/models/gemini-4-hydrogen:generateContent"))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"code\":429,\"message\":\"Quota exceeded\",\"status\":\"RESOURCE_EXHAUSTED\"}}"));

        AiGenerationException ex429 = assertThrows(
            AiGenerationException.class,
            () -> service.generateStudyMaterial(new GenerateStudyRequest("Topic", "Enough study notes content for testing 429."))
        );
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex429.getHttpStatus());
        assertTrue(ex429.getMessage().contains("HTTP 429"));
        server.verify();
    }
}
