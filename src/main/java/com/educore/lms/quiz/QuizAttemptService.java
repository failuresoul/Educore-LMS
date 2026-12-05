package com.educore.lms.quiz;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.common.util.GradeScale;
import com.educore.lms.course.Course;
import com.educore.lms.enrollment.EnrollmentService;
import com.educore.lms.notification.ChannelType;
import com.educore.lms.notification.GradeNotification;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Design Pattern: Singleton - Spring-managed singleton service for quiz attempts and auto-grading.
 */
@Service
@RequiredArgsConstructor
public class QuizAttemptService {

    private static final long GRACE_PERIOD_SECONDS = 30L;

    private final QuizAttemptRepository quizAttemptRepository;
    private final QuizRepository quizRepository;
    private final UserRepository userRepository;
    private final EnrollmentService enrollmentService;
    private final QuestionGraderFactory questionGraderFactory;
    private final NotificationService notificationService;
    private final QuizMapper quizMapper;
    private final QuizAttemptMapper quizAttemptMapper;
    private final MeterRegistry meterRegistry;

    @Transactional
    public StartAttemptResponse startAttempt(Long quizId, String studentEmail) {
        User student = findUserByEmail(studentEmail);
        Quiz quiz = findQuizById(quizId);

        if (!quiz.isPublished()) {
            throw new BadRequestException("Quiz is not published");
        }
        if (!enrollmentService.isEnrolled(student.getId(), quiz.getCourse().getId())) {
            throw new ForbiddenOperationException("You must be enrolled in this course to attempt the quiz");
        }

        Instant now = Instant.now();
        if (quiz.getOpensAt() != null && now.isBefore(quiz.getOpensAt())) {
            throw new BadRequestException("Quiz has not opened yet");
        }
        if (quiz.getClosesAt() != null && now.isAfter(quiz.getClosesAt())) {
            throw new BadRequestException("Quiz is already closed");
        }

        int existingCount = quizAttemptRepository.countByQuizIdAndStudentId(quizId, student.getId());
        if (existingCount >= quiz.getMaxAttempts()) {
            throw new ConflictException("Maximum attempts (" + quiz.getMaxAttempts() + ") exceeded for this quiz");
        }

        QuizAttempt attempt = QuizAttempt.builder()
                .quiz(quiz)
                .student(student)
                .attemptNumber(existingCount + 1)
                .startedAt(now)
                .status(AttemptStatus.IN_PROGRESS)
                .build();

        QuizAttempt saved = quizAttemptRepository.save(attempt);
        meterRegistry.counter("educore.quiz.attempts").increment();
        Instant deadline = computeDeadline(quiz, saved.getStartedAt());
        return new StartAttemptResponse(saved.getId(), saved.getStartedAt(), deadline, quizMapper.toStudentView(quiz));
    }

    @Transactional(noRollbackFor = BadRequestException.class)
    public AttemptResultResponse submitAttempt(
            Long attemptId,
            Map<Long, Set<Long>> submittedAnswers,
            String studentEmail
    ) {
        User student = findUserByEmail(studentEmail);
        QuizAttempt attempt = findAttemptById(attemptId);

        if (!attempt.getStudent().getId().equals(student.getId())) {
            throw new ForbiddenOperationException("You are not authorized to submit this quiz attempt");
        }
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw new ConflictException("Quiz attempt has already been finalized");
        }

        Quiz quiz = attempt.getQuiz();
        Instant now = Instant.now();
        Instant deadline = computeDeadline(quiz, attempt.getStartedAt());
        boolean expired = deadline != null && now.isAfter(deadline.plusSeconds(GRACE_PERIOD_SECONDS));

        Map<Long, Set<Long>> answersMap = submittedAnswers != null ? submittedAnswers : Map.of();
        double totalScore = 0.0;

        if (quiz.getQuestions() != null) {
            for (Question question : quiz.getQuestions()) {
                Set<Long> selected = answersMap.getOrDefault(question.getId(), Set.of());
                double marksAwarded = questionGraderFactory.getGrader(question.getType()).grade(question, selected);
                totalScore += marksAwarded;

                AttemptAnswer answer = AttemptAnswer.builder()
                        .questionId(question.getId())
                        .selectedOptionIds(new LinkedHashSet<>(selected))
                        .marksAwarded(marksAwarded)
                        .build();
                attempt.addAnswer(answer);
            }
        }

        double totalMarks = quiz.getTotalMarks();
        double percentage = totalMarks > 0.0
                ? Math.min(100.0, Math.max(0.0, (totalScore / totalMarks) * 100.0))
                : 0.0;
        String letterGrade = GradeScale.INSTANCE.letterFor(percentage);

        attempt.setSubmittedAt(now);
        attempt.setScore(totalScore);
        attempt.setPercentage(percentage);
        attempt.setLetterGrade(letterGrade);
        attempt.setStatus(expired ? AttemptStatus.EXPIRED : AttemptStatus.SUBMITTED);

        QuizAttempt saved = quizAttemptRepository.save(attempt);

        double finalScore = totalScore;
        notificationService.notifyUsers(
                List.of(student),
                channel -> new GradeNotification(channel, quiz.getTitle(), finalScore, letterGrade),
                Set.of(ChannelType.IN_APP, ChannelType.EMAIL)
        );

        if (expired) {
            throw new BadRequestException("Submission received after the time limit + 30s grace period; attempt marked EXPIRED");
        }

        return quizAttemptMapper.toResultResponse(saved, isQuizClosed(quiz, now));
    }

    @Transactional(readOnly = true)
    public AttemptResultResponse getAttempt(Long attemptId, String currentUserEmail) {
        User currentUser = findUserByEmail(currentUserEmail);
        QuizAttempt attempt = findAttemptById(attemptId);
        Quiz quiz = attempt.getQuiz();

        boolean isStudentOwner = attempt.getStudent().getId().equals(currentUser.getId());
        boolean isTeacherOrAdmin = isAdminOrCourseOwner(quiz.getCourse(), currentUser);

        if (!isStudentOwner && !isTeacherOrAdmin) {
            throw new ForbiddenOperationException("You are not authorized to view this quiz attempt");
        }

        boolean revealCorrectAnswers = isTeacherOrAdmin || isQuizClosed(quiz, Instant.now());
        return quizAttemptMapper.toResultResponse(attempt, revealCorrectAnswers);
    }

    /**
     * Returns the current student's own attempts at a quiz, newest first, so clients can show
     * attempts used/left and past results. Correct answers are revealed only once the quiz has closed.
     */
    @Transactional(readOnly = true)
    public List<AttemptResultResponse> getMyAttempts(Long quizId, String studentEmail) {
        User student = findUserByEmail(studentEmail);
        Quiz quiz = findQuizById(quizId);
        if (!enrollmentService.isEnrolled(student.getId(), quiz.getCourse().getId())) {
            throw new ForbiddenOperationException("You must be enrolled in this course to view your quiz attempts");
        }
        boolean revealCorrectAnswers = isQuizClosed(quiz, Instant.now());

        return quizAttemptRepository.findByQuizIdAndStudentIdOrderByStartedAtDesc(quizId, student.getId()).stream()
                .map(attempt -> quizAttemptMapper.toResultResponse(attempt, revealCorrectAnswers))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AttemptResultResponse> getQuizAttempts(Long quizId, String currentUserEmail) {
        User currentUser = findUserByEmail(currentUserEmail);
        Quiz quiz = findQuizById(quizId);

        if (!isAdminOrCourseOwner(quiz.getCourse(), currentUser)) {
            throw new ForbiddenOperationException("You are not authorized to view attempts for this quiz");
        }

        return quizAttemptRepository.findByQuizIdOrderByStartedAtDesc(quizId).stream()
                .map(attempt -> quizAttemptMapper.toResultResponse(attempt, true))
                .toList();
    }

    private Instant computeDeadline(Quiz quiz, Instant startedAt) {
        Instant timeLimitEnd = quiz.getTimeLimitMinutes() != null && quiz.getTimeLimitMinutes() > 0
                ? startedAt.plusSeconds(quiz.getTimeLimitMinutes() * 60L)
                : null;
        Instant closesAt = quiz.getClosesAt();
        if (timeLimitEnd != null && closesAt != null) {
            return timeLimitEnd.isBefore(closesAt) ? timeLimitEnd : closesAt;
        }
        return timeLimitEnd != null ? timeLimitEnd : closesAt;
    }

    private boolean isQuizClosed(Quiz quiz, Instant now) {
        return quiz.getClosesAt() != null && now.isAfter(quiz.getClosesAt());
    }

    private boolean isAdminOrCourseOwner(Course course, User user) {
        boolean isAdmin = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(role -> role.getName() == RoleName.ADMIN);
        boolean isOwner = course.getTeacher() != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(user.getId());
        return isAdmin || isOwner;
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }

    private Quiz findQuizById(Long quizId) {
        return quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));
    }

    private QuizAttempt findAttemptById(Long attemptId) {
        return quizAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz attempt not found with id: " + attemptId));
    }
}
