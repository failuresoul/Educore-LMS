package com.educore.lms.quiz;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.ChannelType;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.notification.QuizPublishedNotification;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Design Pattern: Singleton - Spring-managed singleton service component for quiz management.
 */
@Service
@RequiredArgsConstructor
public class QuizService {

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final QuizMapper quizMapper;

    @Transactional(readOnly = true)
    public List<QuizView> getQuizzesByCourse(Long courseId, String currentUserEmail) {
        Course course = getCourseById(courseId);
        User currentUser = getUserByEmail(currentUserEmail);

        if (isAdminOrCourseOwner(course, currentUser)) {
            return quizRepository.findByCourseIdOrderByCreatedAtDesc(courseId).stream()
                    .map(quiz -> (QuizView) quizMapper.toTeacherView(quiz))
                    .toList();
        }

        verifyActiveEnrollment(currentUser.getId(), courseId);
        return quizRepository.findByCourseIdAndPublishedTrueOrderByCreatedAtDesc(courseId).stream()
                .map(quiz -> (QuizView) quizMapper.toStudentView(quiz))
                .toList();
    }

    @Transactional
    public QuizTeacherView createQuiz(Long courseId, QuizRequest request, String currentUserEmail) {
        Course course = getCourseById(courseId);
        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(course, currentUser, "create quizzes in");

        validateQuizRequest(request);

        Quiz quiz = quizMapper.toQuizEntity(request, course);
        Quiz saved = quizRepository.save(quiz);
        return quizMapper.toTeacherView(saved);
    }

    @Transactional(readOnly = true)
    public QuizView getQuizById(Long quizId, String currentUserEmail) {
        Quiz quiz = findQuizOrThrow(quizId);
        User currentUser = getUserByEmail(currentUserEmail);

        if (isAdminOrCourseOwner(quiz.getCourse(), currentUser)) {
            return quizMapper.toTeacherView(quiz);
        }

        verifyActiveEnrollment(currentUser.getId(), quiz.getCourse().getId());
        if (!quiz.isPublished()) {
            throw new ForbiddenOperationException("Quiz is not published");
        }

        return quizMapper.toStudentView(quiz);
    }

    @Transactional
    public QuizTeacherView updateQuiz(Long quizId, QuizRequest request, String currentUserEmail) {
        Quiz quiz = findQuizOrThrow(quizId);
        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(quiz.getCourse(), currentUser, "update quizzes in");

        validateQuizRequest(request);

        quizMapper.updateQuizFromRequest(quiz, request);
        Quiz saved = quizRepository.save(quiz);
        return quizMapper.toTeacherView(saved);
    }

    @Transactional
    public void deleteQuiz(Long quizId, String currentUserEmail) {
        Quiz quiz = findQuizOrThrow(quizId);
        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(quiz.getCourse(), currentUser, "delete quizzes in");

        quizRepository.delete(quiz);
    }

    @Transactional
    public QuizTeacherView publishQuiz(Long quizId, Boolean published, String currentUserEmail) {
        Quiz quiz = findQuizOrThrow(quizId);
        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(quiz.getCourse(), currentUser, "publish quizzes in");

        boolean targetState = published != null ? published : true;
        if (targetState && (quiz.getQuestions() == null || quiz.getQuestions().isEmpty())) {
            throw new BadRequestException("Cannot publish a quiz with zero questions");
        }

        boolean wasPublished = quiz.isPublished();
        quiz.setPublished(targetState);
        Quiz saved = quizRepository.save(quiz);

        if (targetState && !wasPublished) {
            notifyEnrolledStudents(saved);
        }

        return quizMapper.toTeacherView(saved);
    }

    @Transactional
    public QuestionTeacherView addQuestion(Long quizId, QuestionRequest request, String currentUserEmail) {
        Quiz quiz = findQuizOrThrow(quizId);
        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(quiz.getCourse(), currentUser, "add questions to quizzes in");

        validateQuestionRequest(request);

        int position = request.position() != null
                ? request.position()
                : quiz.getQuestions().size() + 1;

        Question question = quizMapper.toQuestionEntity(request, quiz, position);
        quiz.addQuestion(question);
        Question saved = questionRepository.save(question);
        return quizMapper.toQuestionTeacherView(saved);
    }

    @Transactional
    public QuestionTeacherView updateQuestion(Long questionId, QuestionRequest request, String currentUserEmail) {
        Question question = findQuestionOrThrow(questionId);
        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(question.getQuiz().getCourse(), currentUser, "update questions in");

        validateQuestionRequest(request);

        quizMapper.updateQuestionFromRequest(question, request);
        Question saved = questionRepository.save(question);
        return quizMapper.toQuestionTeacherView(saved);
    }

    @Transactional
    public void deleteQuestion(Long questionId, String currentUserEmail) {
        Question question = findQuestionOrThrow(questionId);
        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(question.getQuiz().getCourse(), currentUser, "delete questions in");

        Quiz quiz = question.getQuiz();
        if (quiz != null) {
            quiz.removeQuestion(question);
        }
        questionRepository.delete(question);
    }

    private void notifyEnrolledStudents(Quiz quiz) {
        List<User> enrolledStudents = enrollmentRepository
                .findByCourseIdAndStatus(quiz.getCourse().getId(), EnrollmentStatus.ACTIVE)
                .stream()
                .map(Enrollment::getStudent)
                .toList();

        if (!enrolledStudents.isEmpty()) {
            notificationService.notifyUsers(
                    enrolledStudents,
                    channel -> new QuizPublishedNotification(channel, quiz.getTitle(), quiz.getOpensAt()),
                    Set.of(ChannelType.IN_APP, ChannelType.EMAIL)
            );
        }
    }

    private void validateQuizRequest(QuizRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new BadRequestException("Quiz title is required");
        }
        if (request.opensAt() != null && request.closesAt() != null
                && !request.closesAt().isAfter(request.opensAt())) {
            throw new BadRequestException("Quiz closesAt must be after opensAt");
        }
        if (request.timeLimitMinutes() != null && request.timeLimitMinutes() <= 0) {
            throw new BadRequestException("Time limit must be greater than zero");
        }
        if (request.maxAttempts() != null && request.maxAttempts() < 1) {
            throw new BadRequestException("Max attempts must be at least 1");
        }
    }

    private void validateQuestionRequest(QuestionRequest request) {
        if (request == null || request.text() == null || request.text().isBlank()) {
            throw new BadRequestException("Question text is required");
        }
        if (request.type() == null) {
            throw new BadRequestException("Question type is required");
        }
        if (request.marks() <= 0) {
            throw new BadRequestException("Question marks must be greater than zero");
        }
        if (request.options() == null || request.options().isEmpty()) {
            throw new BadRequestException("Question must have options");
        }
        for (QuestionOptionRequest option : request.options()) {
            if (option == null || option.text() == null || option.text().isBlank()) {
                throw new BadRequestException("Option text must not be blank");
            }
        }

        long correctCount = request.options().stream()
                .filter(QuestionOptionRequest::correct)
                .count();

        switch (request.type()) {
            case SINGLE_CHOICE -> {
                if (request.options().size() < 2) {
                    throw new BadRequestException("Single-choice question must have at least 2 options");
                }
                if (correctCount != 1) {
                    throw new BadRequestException("Single-choice question must have exactly one correct option");
                }
            }
            case TRUE_FALSE -> {
                if (request.options().size() != 2) {
                    throw new BadRequestException("True/False question must have exactly 2 options");
                }
                if (correctCount != 1) {
                    throw new BadRequestException("True/False question must have exactly one correct option");
                }
            }
            case MULTIPLE_CHOICE -> {
                if (request.options().size() < 2) {
                    throw new BadRequestException("Multiple-choice question must have at least 2 options");
                }
                if (correctCount < 1) {
                    throw new BadRequestException("Multiple-choice question must have at least one correct option");
                }
            }
        }
    }

    private Course getCourseById(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
    }

    private Quiz findQuizOrThrow(Long quizId) {
        return quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));
    }

    private Question findQuestionOrThrow(Long questionId) {
        return questionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found with id: " + questionId));
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }

    private void verifyActiveEnrollment(Long studentId, Long courseId) {
        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(
                studentId, courseId, EnrollmentStatus.ACTIVE);
        if (!enrolled) {
            throw new ForbiddenOperationException("You must be enrolled in this course to access its quizzes");
        }
    }

    private void verifyCourseOwnerOrAdmin(Course course, User currentUser, String action) {
        if (!isAdminOrCourseOwner(course, currentUser)) {
            throw new ForbiddenOperationException("You are not authorized to " + action + " this course");
        }
    }

    private boolean isAdminOrCourseOwner(Course course, User user) {
        return isAdmin(user) || isTeacherOwner(course, user);
    }

    private boolean isTeacherOwner(Course course, User user) {
        return course != null
                && course.getTeacher() != null
                && user != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(user.getId());
    }

    private boolean isAdmin(User user) {
        return user != null
                && user.getRoles() != null
                && user.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN);
    }
}
