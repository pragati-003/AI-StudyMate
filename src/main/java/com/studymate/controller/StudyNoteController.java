package com.studymate.controller;

import com.studymate.dto.NoteDetailResponse;
import com.studymate.dto.NoteSummaryResponse;
import com.studymate.dto.SaveNoteRequest;
import com.studymate.service.StudyNoteService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notes")
public class StudyNoteController {

    private final StudyNoteService studyNoteService;

    public StudyNoteController(StudyNoteService studyNoteService) {
        this.studyNoteService = studyNoteService;
    }

    @PostMapping
    public ResponseEntity<NoteDetailResponse> saveNote(@RequestBody SaveNoteRequest request) {
        NoteDetailResponse saved = studyNoteService.saveNote(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping
    public ResponseEntity<List<NoteSummaryResponse>> listNotes() {
        return ResponseEntity.ok(studyNoteService.listNotes());
    }

    @GetMapping("/{id}")
    public ResponseEntity<NoteDetailResponse> getNote(@PathVariable Long id) {
        return ResponseEntity.ok(studyNoteService.getNoteById(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteNote(@PathVariable Long id) {
        studyNoteService.deleteNote(id);
        return ResponseEntity.noContent().build();
    }
}
