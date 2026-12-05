package com.educore.lms.quiz;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    List<Quiz> findByCourseIdOrderByCreatedAtDesc(Long courseId);

    List<Quiz> findByCourseIdAndPublishedTrueOrderByCreatedAtDesc(Long courseId);
}
