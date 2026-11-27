package com.studymate.service;

import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.studymate.dto.FlashcardDto;
import com.studymate.dto.GenerateStudyRequest;
import com.studymate.dto.GenerateStudyResponse;
import com.studymate.exception.AiGenerationException;
import com.studymate.exception.BadRequestException;
import com.studymate.exception.ConfigurationException;

import jakarta.annotation.PostConstruct;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);
    private static final int REQUIRED_FLASHCARDS = StudyNoteService.REQUIRED_FLASHCARD_COUNT;
    private static final int MAX_TITLE_LENGTH = 255;
    private static final int MIN_CONTENT_LENGTH = 20;
    private static final int MAX_CONTENT_LENGTH = 50_000;
    private static final int MAX_ERROR_BODY_LENGTH = 300;
    private static final Pattern KEY_PARAM_PATTERN = Pattern.compile("(?i)([?&]key=)[^&\\s\"']+");
    private static final Pattern GOOGLE_KEY_PATTERN = Pattern.compile("\\b(?:AIza[0-9A-Za-z_-]{10,}|AQ\\.[0-9A-Za-z_.-]{10,})\\b");

    private final RestClient geminiRestClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;

    public GeminiService(
            RestClient geminiRestClient,
            ObjectMapper objectMapper,
            @Value("${gemini.api.key:}") String apiKey,
            @Value("${gemini.api.model:gemini-2.5-flash}") String model
    ) {
        this.geminiRestClient = geminiRestClient;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = normalizeModelName(model);
    }

    private static String normalizeModelName(String rawModel) {
        if (rawModel == null || rawModel.isBlank()) {
            return "gemini-2.5-flash";
        }
        String trimmed = rawModel.trim();
        if (trimmed.startsWith("models/")) {
            trimmed = trimmed.substring("models/".length());
        }
        return trimmed.isBlank() ? "gemini-2.5-flash" : trimmed;
    }

    @PostConstruct
    void checkConfigurationOnStartup() {
        if (apiKey.isBlank()) {
            log.warn("GEMINI_API_KEY is not configured. Application started, but /api/study/generate will fail until GEMINI_API_KEY is set.");
        } else {
            log.info("Gemini integration configured with model '{}'.", model);
        }
    }

    public GenerateStudyResponse generateStudyMaterial(GenerateStudyRequest request) {
        validateRequest(request);

        if (apiKey.isBlank()) {
            throw new ConfigurationException(
                    "Gemini API key is not configured. Set the GEMINI_API_KEY environment variable and restart the server."
            );
        }

        String title = request.title().trim();
        String content = request.content().trim();
        String payload = buildGeminiRequestBody(title, content);

        String rawApiResponse;
        try {
            rawApiResponse = geminiRestClient.post()
                    .uri("/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            throw mapGeminiHttpError(ex);
        } catch (ResourceAccessException ex) {
            if (ex.getCause() instanceof SocketTimeoutException) {
                throw new AiGenerationException(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "Google Gemini API request timed out. Please try again.",
                        ex
                );
            }
            throw new AiGenerationException(
                    HttpStatus.BAD_GATEWAY,
                    "Could not reach the Google Gemini API. Check your network connection and try again.",
                    ex
            );
        }

        return parseAndValidateGeminiResponse(title, rawApiResponse);
    }

    GenerateStudyResponse parseAndValidateGeminiResponse(String title, String rawApiResponse) {
        if (rawApiResponse == null || rawApiResponse.isBlank()) {
            throw new AiGenerationException("Google Gemini returned an empty response.");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(rawApiResponse);
        } catch (JacksonException ex) {
            throw new AiGenerationException("Google Gemini returned an unreadable response format.", ex);
        }

        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            String blockReason = root.path("promptFeedback").path("blockReason").asString("");
            if (!blockReason.isBlank()) {
                throw new AiGenerationException("Gemini blocked this request (" + blockReason + "). Try revising the study notes.");
            }
            throw new AiGenerationException("Google Gemini did not return any study material candidates.");
        }

        String generatedText = candidates.get(0)
                .path("content")
                .path("parts")
                .path(0)
                .path("text")
                .asString("");

        if (generatedText.isBlank()) {
            throw new AiGenerationException("Google Gemini returned empty generated content.");
        }

        String cleanedJson = stripMarkdownCodeFences(generatedText);

        JsonNode studyJson;
        try {
            studyJson = objectMapper.readTree(cleanedJson);
        } catch (JacksonException ex) {
            throw new AiGenerationException("AI returned malformed JSON. Please click Generate again.", ex);
        }

        String summary = studyJson.path("summary").asString("").trim();
        if (summary.isBlank()) {
            throw new AiGenerationException("AI response is missing a valid summary.");
        }

        JsonNode flashcardsNode = studyJson.path("flashcards");
        if (!flashcardsNode.isArray() || flashcardsNode.size() != REQUIRED_FLASHCARDS) {
            int actualCount = flashcardsNode.isArray() ? flashcardsNode.size() : 0;
            throw new AiGenerationException(
                    "AI returned " + actualCount + " flashcards instead of the required " + REQUIRED_FLASHCARDS + ". Please try again."
            );
        }

        List<FlashcardDto> flashcards = new ArrayList<>(REQUIRED_FLASHCARDS);
        for (int i = 0; i < flashcardsNode.size(); i++) {
            JsonNode card = flashcardsNode.get(i);
            String question = card.path("question").asString("").trim();
            String answer = card.path("answer").asString("").trim();
            if (question.isBlank() || answer.isBlank()) {
                throw new AiGenerationException("AI returned an incomplete flashcard at position " + (i + 1) + ". Please try again.");
            }
            flashcards.add(new FlashcardDto(question, answer));
        }

        return new GenerateStudyResponse(title, summary, List.copyOf(flashcards));
    }

    private void validateRequest(GenerateStudyRequest request) {
        if (request == null) {
            throw new BadRequestException("Request body is required.");
        }
        if (request.title() == null || request.title().isBlank()) {
            throw new BadRequestException("Topic title is required.");
        }
        if (request.title().trim().length() > MAX_TITLE_LENGTH) {
            throw new BadRequestException("Topic title must not exceed " + MAX_TITLE_LENGTH + " characters.");
        }
        if (request.content() == null || request.content().isBlank()) {
            throw new BadRequestException("Study notes content is required.");
        }
        String trimmedContent = request.content().trim();
        if (trimmedContent.length() < MIN_CONTENT_LENGTH) {
            throw new BadRequestException("Please enter at least " + MIN_CONTENT_LENGTH + " characters of study notes.");
        }
        if (trimmedContent.length() > MAX_CONTENT_LENGTH) {
            throw new BadRequestException("Study notes must not exceed " + MAX_CONTENT_LENGTH + " characters.");
        }
    }

    private String buildGeminiRequestBody(String title, String content) {
        String prompt = """
            You are an expert study assistant.
            Analyze the student's topic and study notes below and produce:
            1. One concise, clear summary (3 to 5 sentences) capturing the core concepts.
            2. Exactly 10 high-quality question-and-answer flashcards covering key definitions, concepts, and relationships from the notes.

            Return ONLY valid JSON matching this exact structure:
            {
              "summary": "...",
              "flashcards": [
                { "question": "...", "answer": "..." }
              ]
            }

            Topic Title: %s

            Study Notes:
            %s
            """.formatted(title, content);

        ObjectNode root = objectMapper.createObjectNode();

        ArrayNode contents = root.putArray("contents");
        ObjectNode userTurn = contents.addObject();
        ArrayNode parts = userTurn.putArray("parts");
        parts.addObject().put("text", prompt);

        ObjectNode generationConfig = root.putObject("generationConfig");
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("temperature", 0.4);

        ObjectNode schema = generationConfig.putObject("responseSchema");
        schema.put("type", "OBJECT");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("summary").put("type", "STRING");

        ObjectNode flashcardsSchema = properties.putObject("flashcards");
        flashcardsSchema.put("type", "ARRAY");
        flashcardsSchema.put("minItems", REQUIRED_FLASHCARDS);
        flashcardsSchema.put("maxItems", REQUIRED_FLASHCARDS);

        ObjectNode itemSchema = flashcardsSchema.putObject("items");
        itemSchema.put("type", "OBJECT");
        ObjectNode itemProps = itemSchema.putObject("properties");
        itemProps.putObject("question").put("type", "STRING");
        itemProps.putObject("answer").put("type", "STRING");
        ArrayNode itemRequired = itemSchema.putArray("required");
        itemRequired.add("question");
        itemRequired.add("answer");

        ArrayNode rootRequired = schema.putArray("required");
        rootRequired.add("summary");
        rootRequired.add("flashcards");

        return objectMapper.writeValueAsString(root);
    }

    private AiGenerationException mapGeminiHttpError(RestClientResponseException ex) {
        int statusCode = ex.getStatusCode().value();
        String upstreamDetail = extractSanitizedUpstreamError(ex.getResponseBodyAsString());
        log.warn("Gemini API upstream error for model '{}': HTTP {} - {}",
                model, statusCode, upstreamDetail.isBlank() ? "<empty body>" : upstreamDetail);

        String detailSuffix = upstreamDetail.isBlank() ? "" : ": " + upstreamDetail;

        if (statusCode == 400) {
            return new AiGenerationException(
                    HttpStatus.BAD_GATEWAY,
                    "Gemini API rejected the request (HTTP 400)" + detailSuffix,
                    ex
            );
        }
        if (statusCode == 401 || statusCode == 403) {
            return new AiGenerationException(
                    HttpStatus.BAD_GATEWAY,
                    "Gemini API authentication or permission error (HTTP " + statusCode + ")" + detailSuffix,
                    ex
            );
        }
        if (statusCode == 404) {
            return new AiGenerationException(
                    HttpStatus.BAD_GATEWAY,
                    "Configured Gemini model '" + model + "' was not found (HTTP 404)" + detailSuffix,
                    ex
            );
        }
        if (statusCode == 429) {
            return new AiGenerationException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Gemini API rate limit or quota exceeded (HTTP 429)" + detailSuffix,
                    ex
            );
        }
        if (statusCode == 503) {
            return new AiGenerationException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Gemini model '" + model + "' is temporarily unavailable (HTTP 503)" + detailSuffix,
                    ex
            );
        }
        if (statusCode == 504) {
            return new AiGenerationException(
                    HttpStatus.GATEWAY_TIMEOUT,
                    "Gemini API gateway timeout (HTTP 504)" + detailSuffix,
                    ex
            );
        }
        return new AiGenerationException(
                HttpStatus.BAD_GATEWAY,
                "Gemini API returned an upstream error (HTTP " + statusCode + ")" + detailSuffix,
                ex
        );
    }

    String extractSanitizedUpstreamError(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return "";
        }

        String extracted = "";
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            JsonNode errorNode = root.path("error");
            String message = errorNode.path("message").asString("").trim();
            String status = errorNode.path("status").asString("").trim();
            String code = errorNode.path("code").asString("").trim();
            if (!message.isBlank()) {
                extracted = message;
                if (!status.isBlank()) {
                    extracted = "[" + status + "] " + extracted;
                } else if (!code.isBlank() && !code.matches("\\d+")) {
                    extracted = "[" + code + "] " + extracted;
                }
            }
        } catch (JacksonException ignored) {
            // Fall back to sanitized raw text when upstream body is not JSON.
        }

        if (extracted.isBlank()) {
            extracted = rawBody;
        }

        return sanitizeSensitiveText(extracted);
    }

    private String sanitizeSensitiveText(String text) {
        String sanitized = text.replaceAll("\\s+", " ").trim();
        if (!apiKey.isBlank()) {
            sanitized = sanitized.replace(apiKey, "[REDACTED]");
        }
        sanitized = KEY_PARAM_PATTERN.matcher(sanitized).replaceAll("$1[REDACTED]");
        sanitized = GOOGLE_KEY_PATTERN.matcher(sanitized).replaceAll("[REDACTED]");
        if (sanitized.length() > MAX_ERROR_BODY_LENGTH) {
            sanitized = sanitized.substring(0, MAX_ERROR_BODY_LENGTH) + "...";
        }
        return sanitized;
    }

    private String stripMarkdownCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }
}
