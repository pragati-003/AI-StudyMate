package com.studymate.dto;

public record FlashcardDto(
    Long id,
    String question,
    String answer
) {
    public FlashcardDto(String question, String answer) {
        this(null, question, answer);
    }
}
