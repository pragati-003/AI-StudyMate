package com.studymate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.studymate.dto.FlashcardDto;
import com.studymate.dto.GenerateStudyResponse;
import com.studymate.exception.ConfigurationException;
import com.studymate.service.GeminiService;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StudyGenerationController.class)
class StudyGenerationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GeminiService geminiService;

    @Test
    void generateReturnsSummaryAndTenFlashcards() throws Exception {
        List<FlashcardDto> cards = IntStream.rangeClosed(1, 10)
            .mapToObj(i -> new FlashcardDto("Question " + i, "Answer " + i))
            .toList();
        when(geminiService.generateStudyMaterial(any()))
            .thenReturn(new GenerateStudyResponse("Photosynthesis", "Plants convert light into energy.", cards));

        mockMvc.perform(post("/api/study/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Photosynthesis\",\"content\":\"Chlorophyll absorbs sunlight in plant leaves.\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Photosynthesis"))
            .andExpect(jsonPath("$.summary").value("Plants convert light into energy."))
            .andExpect(jsonPath("$.flashcards.length()").value(10));
    }

    @Test
    void generateReturns503WhenApiKeyMissing() throws Exception {
        when(geminiService.generateStudyMaterial(any()))
            .thenThrow(new ConfigurationException("Gemini API key is not configured."));

        mockMvc.perform(post("/api/study/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Topic\",\"content\":\"Enough study notes content for testing.\"}"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.status").value(503));
    }
}
