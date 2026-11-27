package com.studymate.dto;

import java.time.LocalDateTime;

public record NoteSummaryResponse(
    Long id,
    String title,
    String summary,
    int flashcardCount,
    LocalDateTime createdAt
) {
}
