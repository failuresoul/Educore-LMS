package com.educore.lms.quiz;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    int countByQuizIdAndStudentId(Long quizId, Long studentId);

    List<QuizAttempt> findByQuizIdOrderByStartedAtDesc(Long quizId);

    List<QuizAttempt> findByQuizIdAndStudentIdOrderByStartedAtDesc(Long quizId, Long studentId);

    List<QuizAttempt> findByStudentIdAndQuizCourseId(Long studentId, Long courseId);

    List<QuizAttempt> findByQuizCourseId(Long courseId);

    List<QuizAttempt> findByStudentId(Long studentId);
}
