package com.studymate.repository;

import com.studymate.model.StudyNote;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyNoteRepository extends JpaRepository<StudyNote, Long> {

    @EntityGraph(attributePaths = "flashcards")
    List<StudyNote> findAllByOrderByCreatedAtDescIdDesc();

    @EntityGraph(attributePaths = "flashcards")
    Optional<StudyNote> findWithFlashcardsById(Long id);
}
