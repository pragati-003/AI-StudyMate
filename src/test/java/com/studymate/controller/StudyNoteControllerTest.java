package com.studymate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.studymate.dto.FlashcardDto;
import com.studymate.dto.NoteDetailResponse;
import com.studymate.dto.NoteSummaryResponse;
import com.studymate.exception.ResourceNotFoundException;
import com.studymate.service.StudyNoteService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StudyNoteController.class)
class StudyNoteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudyNoteService studyNoteService;

    @Test
    void postNotesReturnsCreatedNote() throws Exception {
        List<FlashcardDto> cards = IntStream.rangeClosed(1, 10)
            .mapToObj(i -> new FlashcardDto((long) i, "Q" + i, "A" + i))
            .toList();
        NoteDetailResponse saved = new NoteDetailResponse(
            1L,
            "Java Streams",
            "Notes content",
            "Concise summary",
            LocalDateTime.now(),
            cards
        );
        when(studyNoteService.saveNote(any())).thenReturn(saved);

        String requestBody = """
            {
              "title": "Java Streams",
              "content": "Notes content",
              "summary": "Concise summary",
              "flashcards": [
                {"question":"Q1","answer":"A1"},
                {"question":"Q2","answer":"A2"},
                {"question":"Q3","answer":"A3"},
                {"question":"Q4","answer":"A4"},
                {"question":"Q5","answer":"A5"},
                {"question":"Q6","answer":"A6"},
                {"question":"Q7","answer":"A7"},
                {"question":"Q8","answer":"A8"},
                {"question":"Q9","answer":"A9"},
                {"question":"Q10","answer":"A10"}
              ]
            }
            """;

        mockMvc.perform(post("/api/notes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.title").value("Java Streams"))
            .andExpect(jsonPath("$.flashcards.length()").value(10));
    }

    @Test
    void getNotesReturnsList() throws Exception {
        when(studyNoteService.listNotes()).thenReturn(List.of(
            new NoteSummaryResponse(1L, "Java Streams", "Concise summary", 10, LocalDateTime.now())
        ));

        mockMvc.perform(get("/api/notes"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(1))
            .andExpect(jsonPath("$[0].flashcardCount").value(10));
    }

    @Test
    void getMissingNoteReturns404() throws Exception {
        when(studyNoteService.getNoteById(999L))
            .thenThrow(new ResourceNotFoundException("Study note not found with id: 999"));

        mockMvc.perform(get("/api/notes/999"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void deleteNoteReturnsNoContent() throws Exception {
        doNothing().when(studyNoteService).deleteNote(1L);

        mockMvc.perform(delete("/api/notes/1"))
            .andExpect(status().isNoContent());
    }
}
