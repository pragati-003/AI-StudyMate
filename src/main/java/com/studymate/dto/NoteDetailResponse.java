package com.studymate.dto;

import java.time.LocalDateTime;
import java.util.List;

public record NoteDetailResponse(
    Long id,
    String title,
    String content,
    String summary,
    LocalDateTime createdAt,
    List<FlashcardDto> flashcards
) {
}
