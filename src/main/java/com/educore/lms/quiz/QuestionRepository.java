package com.educore.lms.quiz;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    int countByQuizId(Long quizId);
}
