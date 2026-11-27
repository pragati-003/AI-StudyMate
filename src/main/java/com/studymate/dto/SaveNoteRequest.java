package com.studymate.dto;

import java.util.List;

public record SaveNoteRequest(
    String title,
    String content,
    String summary,
    List<FlashcardDto> flashcards
) {
}
