package com.studymate.service;

import com.studymate.dto.FlashcardDto;
import com.studymate.dto.NoteDetailResponse;
import com.studymate.dto.NoteSummaryResponse;
import com.studymate.dto.SaveNoteRequest;
import com.studymate.exception.BadRequestException;
import com.studymate.exception.ResourceNotFoundException;
import com.studymate.model.Flashcard;
import com.studymate.model.StudyNote;
import com.studymate.repository.StudyNoteRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudyNoteService {

    public static final int REQUIRED_FLASHCARD_COUNT = 10;
    private static final int MAX_TITLE_LENGTH = 255;

    private final StudyNoteRepository studyNoteRepository;

    public StudyNoteService(StudyNoteRepository studyNoteRepository) {
        this.studyNoteRepository = studyNoteRepository;
    }

    @Transactional
    public NoteDetailResponse saveNote(SaveNoteRequest request) {
        validateSaveRequest(request);

        StudyNote note = new StudyNote(
            request.title().trim(),
            request.content().trim(),
            request.summary().trim()
        );

        for (FlashcardDto cardDto : request.flashcards()) {
            note.addFlashcard(new Flashcard(
                cardDto.question().trim(),
                cardDto.answer().trim()
            ));
        }

        StudyNote saved = studyNoteRepository.save(note);
        return toDetailResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<NoteSummaryResponse> listNotes() {
        return studyNoteRepository.findAllByOrderByCreatedAtDescIdDesc()
            .stream()
            .map(note -> new NoteSummaryResponse(
                note.getId(),
                note.getTitle(),
                note.getSummary(),
                note.getFlashcards().size(),
                note.getCreatedAt()
            ))
            .toList();
    }

    @Transactional(readOnly = true)
    public NoteDetailResponse getNoteById(Long id) {
        StudyNote note = studyNoteRepository.findWithFlashcardsById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Study note not found with id: " + id));
        return toDetailResponse(note);
    }

    @Transactional
    public void deleteNote(Long id) {
        StudyNote note = studyNoteRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Study note not found with id: " + id));
        studyNoteRepository.delete(note);
    }

    private void validateSaveRequest(SaveNoteRequest request) {
        if (request == null) {
            throw new BadRequestException("Request body is required.");
        }
        if (isBlank(request.title())) {
            throw new BadRequestException("Topic title is required.");
        }
        if (request.title().trim().length() > MAX_TITLE_LENGTH) {
            throw new BadRequestException("Topic title must not exceed " + MAX_TITLE_LENGTH + " characters.");
        }
        if (isBlank(request.content())) {
            throw new BadRequestException("Study notes content is required.");
        }
        if (isBlank(request.summary())) {
            throw new BadRequestException("Summary is required.");
        }
        if (request.flashcards() == null || request.flashcards().size() != REQUIRED_FLASHCARD_COUNT) {
            throw new BadRequestException("Exactly " + REQUIRED_FLASHCARD_COUNT + " flashcards are required.");
        }
        for (int i = 0; i < request.flashcards().size(); i++) {
            FlashcardDto card = request.flashcards().get(i);
            if (card == null || isBlank(card.question()) || isBlank(card.answer())) {
                throw new BadRequestException("Flashcard #" + (i + 1) + " must have a non-empty question and answer.");
            }
        }
    }

    private NoteDetailResponse toDetailResponse(StudyNote note) {
        List<FlashcardDto> cards = note.getFlashcards()
            .stream()
            .map(card -> new FlashcardDto(card.getId(), card.getQuestion(), card.getAnswer()))
            .toList();
        return new NoteDetailResponse(
            note.getId(),
            note.getTitle(),
            note.getContent(),
            note.getSummary(),
            note.getCreatedAt(),
            cards
        );
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
