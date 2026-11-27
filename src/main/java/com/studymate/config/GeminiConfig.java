package com.studymate.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class GeminiConfig {

    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    @Bean
    public RestClient geminiRestClient(
        @Value("${gemini.api.base-url:" + DEFAULT_BASE_URL + "}") String baseUrl
    ) {
        String normalizedBaseUrl = normalizeAndValidateBaseUrl(baseUrl);

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(45));

        return RestClient.builder()
            .baseUrl(normalizedBaseUrl)
            .requestFactory(requestFactory)
            .build();
    }

    static String normalizeAndValidateBaseUrl(String baseUrl) {
        String candidate = (baseUrl == null || baseUrl.isBlank()) ? DEFAULT_BASE_URL : baseUrl.trim();
        while (candidate.endsWith("/")) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }

        URI uri;
        try {
            uri = URI.create(candidate);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                "Invalid gemini.api.base-url configuration. Expected a valid base URL such as " + DEFAULT_BASE_URL,
                ex
            );
        }

        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http"))
                || uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalStateException(
                "Invalid gemini.api.base-url configuration. Expected an HTTP/HTTPS base URL such as " + DEFAULT_BASE_URL
            );
        }

        return candidate;
    }
}
