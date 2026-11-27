package com.studymate.dto;

import java.util.List;

public record GenerateStudyResponse(
    String title,
    String summary,
    List<FlashcardDto> flashcards
) {
}
