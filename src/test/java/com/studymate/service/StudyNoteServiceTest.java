package com.studymate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.studymate.dto.FlashcardDto;
import com.studymate.dto.NoteDetailResponse;
import com.studymate.dto.SaveNoteRequest;
import com.studymate.exception.BadRequestException;
import com.studymate.exception.ResourceNotFoundException;
import com.studymate.model.Flashcard;
import com.studymate.model.StudyNote;
import com.studymate.repository.StudyNoteRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StudyNoteServiceTest {

    @Mock
    private StudyNoteRepository studyNoteRepository;

    @InjectMocks
    private StudyNoteService studyNoteService;

    @Test
    void saveNotePersistsNoteWithExactlyTenFlashcards() {
        List<FlashcardDto> cards = IntStream.rangeClosed(1, 10)
            .mapToObj(i -> new FlashcardDto("Question " + i, "Answer " + i))
            .toList();
        SaveNoteRequest request = new SaveNoteRequest("Operating Systems", "Processes and threads notes.", "Concise summary.", cards);

        when(studyNoteRepository.save(any(StudyNote.class))).thenAnswer(invocation -> {
            StudyNote note = invocation.getArgument(0);
            note.setId(42L);
            note.setCreatedAt(LocalDateTime.now());
            long cardId = 1;
            for (Flashcard card : note.getFlashcards()) {
                card.setId(cardId++);
                card.setCreatedAt(LocalDateTime.now());
            }
            return note;
        });

        NoteDetailResponse response = studyNoteService.saveNote(request);

        assertEquals(42L, response.id());
        assertEquals("Operating Systems", response.title());
        assertEquals(10, response.flashcards().size());
        assertNotNull(response.createdAt());
        verify(studyNoteRepository).save(any(StudyNote.class));
    }

    @Test
    void saveNoteRejectsFewerThanTenFlashcards() {
        List<FlashcardDto> cards = List.of(new FlashcardDto("Q1", "A1"));
        SaveNoteRequest request = new SaveNoteRequest("Title", "Notes", "Summary", cards);

        assertThrows(BadRequestException.class, () -> studyNoteService.saveNote(request));
    }

    @Test
    void deleteNoteThrowsWhenMissing() {
        when(studyNoteRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> studyNoteService.deleteNote(99L));
    }

    @Test
    void deleteNoteRemovesEntityAndCascades() {
        StudyNote note = new StudyNote("Java", "Content", "Summary");
        note.setId(7L);
        when(studyNoteRepository.findById(7L)).thenReturn(Optional.of(note));

        studyNoteService.deleteNote(7L);

        verify(studyNoteRepository).delete(note);
    }
}
