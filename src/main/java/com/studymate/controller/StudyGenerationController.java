package com.studymate.controller;

import com.studymate.dto.GenerateStudyRequest;
import com.studymate.dto.GenerateStudyResponse;
import com.studymate.service.GeminiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/study")
public class StudyGenerationController {

    private final GeminiService geminiService;

    public StudyGenerationController(GeminiService geminiService) {
        this.geminiService = geminiService;
    }

    @PostMapping("/generate")
    public ResponseEntity<GenerateStudyResponse> generate(@RequestBody GenerateStudyRequest request) {
        return ResponseEntity.ok(geminiService.generateStudyMaterial(request));
    }
}
