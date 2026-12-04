package com.educore.lms.progress;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.common.util.GradeScale;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentService;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.quiz.Quiz;
import com.educore.lms.quiz.QuizAttempt;
import com.educore.lms.quiz.QuizAttemptRepository;
import com.educore.lms.quiz.QuizRepository;
import com.educore.lms.submission.Submission;
import com.educore.lms.submission.SubmissionRepository;
import com.educore.lms.submission.SubmissionStatus;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Design Pattern: Singleton - Read-only aggregation service for student course progress, grades, and pending tasks.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgressService {

    public static final double ASSIGNMENT_WEIGHT = 0.60;
    public static final double QUIZ_WEIGHT = 0.40;

    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentService enrollmentService;
    private final CourseRepository courseRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final UserRepository userRepository;

    public StudentProgressResponse getStudentProgress(String studentEmail) {
        User student = findUserByEmail(studentEmail);
        List<Enrollment> activeEnrollments = enrollmentRepository
                .findByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE);

        if (activeEnrollments.isEmpty()) {
            return new StudentProgressResponse(
                    student.getId(),
                    student.getFullName(),
                    student.getEmail(),
                    0.0,
                    0.0,
                    "N/A",
                    List.of(),
                    List.of()
            );
        }

        Instant now = Instant.now();
        List<CourseProgress> courseProgressList = new ArrayList<>();
        List<PendingTask> allPendingTasks = new ArrayList<>();

        for (Enrollment enrollment : activeEnrollments) {
            Course course = enrollment.getCourse();
            CourseSnapshot snapshot = buildCourseSnapshot(student.getId(), course, now);
            courseProgressList.add(snapshot.progress());
            allPendingTasks.addAll(snapshot.pendingTasks());
        }

        allPendingTasks.sort(Comparator.comparing(
                PendingTask::dueAt,
                Comparator.nullsLast(Comparator.naturalOrder())
        ));

        double totalCredits = courseProgressList.stream().mapToDouble(CourseProgress::credit).sum();
        double overallCgpa = totalCredits > 0.0
                ? roundTwo(courseProgressList.stream()
                        .mapToDouble(cp -> cp.gradePoint() * cp.credit())
                        .sum() / totalCredits)
                : roundTwo(courseProgressList.stream()
                        .mapToDouble(CourseProgress::gradePoint)
                        .average()
                        .orElse(0.0));

        double overallAvgPercent = totalCredits > 0.0
                ? clampPercent(courseProgressList.stream()
                        .mapToDouble(cp -> cp.overallPercent() * cp.credit())
                        .sum() / totalCredits)
                : clampPercent(courseProgressList.stream()
                        .mapToDouble(CourseProgress::overallPercent)
                        .average()
                        .orElse(0.0));

        String overallLetter = GradeScale.INSTANCE.letterFor(overallAvgPercent);

        return new StudentProgressResponse(
                student.getId(),
                student.getFullName(),
                student.getEmail(),
                overallCgpa,
                overallAvgPercent,
                overallLetter,
                courseProgressList,
                allPendingTasks
        );
    }

    public CourseProgress getStudentCourseProgress(Long courseId, String studentEmail) {
        User student = findUserByEmail(studentEmail);
        Course course = findCourseById(courseId);

        if (!enrollmentService.isEnrolled(student.getId(), courseId)) {
            throw new ForbiddenOperationException("You must be enrolled in this course to view your progress");
        }

        return buildCourseSnapshot(student.getId(), course, Instant.now()).progress();
    }

    public List<CourseStudentProgressRow> getCourseStudentsProgress(Long courseId, String currentUserEmail) {
        User currentUser = findUserByEmail(currentUserEmail);
        Course course = findCourseById(courseId);

        if (!isAdminOrCourseOwner(course, currentUser)) {
            throw new ForbiddenOperationException("You are not authorized to view student progress for this course");
        }

        Instant now = Instant.now();
        return enrollmentRepository.findByCourseIdWithStudent(courseId).stream()
                .filter(e -> e.getStatus() == EnrollmentStatus.ACTIVE)
                .map(enrollment -> {
                    User student = enrollment.getStudent();
                    CourseProgress progress = buildCourseSnapshot(student.getId(), course, now).progress();
                    return new CourseStudentProgressRow(
                            student.getId(),
                            student.getFullName(),
                            student.getEmail(),
                            progress
                    );
                })
                .toList();
    }

    private CourseSnapshot buildCourseSnapshot(Long studentId, Course course, Instant now) {
        List<Assignment> publishedAssignments = assignmentRepository
                .findByCourseIdAndPublishedTrueOrderByDueAtAsc(course.getId());
        List<Quiz> publishedQuizzes = quizRepository
                .findByCourseIdAndPublishedTrueOrderByCreatedAtDesc(course.getId());

        Map<Long, Submission> submissionByAssignmentId = submissionRepository
                .findByStudentIdAndAssignmentCourseId(studentId, course.getId())
                .stream()
                .collect(Collectors.toMap(
                        sub -> sub.getAssignment().getId(),
                        sub -> sub,
                        (existing, replacement) -> replacement
                ));

        Map<Long, List<QuizAttempt>> attemptsByQuizId = quizAttemptRepository
                .findByStudentIdAndQuizCourseId(studentId, course.getId())
                .stream()
                .collect(Collectors.groupingBy(attempt -> attempt.getQuiz().getId()));

        int assignmentsTotal = publishedAssignments.size();
        int assignmentsSubmitted = 0;
        int assignmentsGraded = 0;
        double assignmentPercentSum = 0.0;

        List<PendingTask> pendingTasks = new ArrayList<>();

        for (Assignment assignment : publishedAssignments) {
            Submission sub = submissionByAssignmentId.get(assignment.getId());
            if (sub != null) {
                assignmentsSubmitted++;
                if (isGradedSubmission(sub)) {
                    assignmentsGraded++;
                    double marks = sub.getFinalMarks() != null ? sub.getFinalMarks() : sub.getMarksObtained();
                    double pct = assignment.getMaxMarks() > 0.0
                            ? clampPercent((marks / assignment.getMaxMarks()) * 100.0)
                            : 0.0;
                    assignmentPercentSum += pct;
                }
            } else {
                boolean overdue = assignment.getDueAt() != null && now.isAfter(assignment.getDueAt());
                pendingTasks.add(new PendingTask(
                        PendingTaskType.ASSIGNMENT,
                        assignment.getId(),
                        assignment.getTitle(),
                        course.getId(),
                        course.getCode(),
                        course.getTitle(),
                        assignment.getDueAt(),
                        overdue
                ));
            }
        }

        double averageAssignmentPercent = assignmentsGraded > 0
                ? roundTwo(assignmentPercentSum / assignmentsGraded)
                : 0.0;

        int quizzesTotal = publishedQuizzes.size();
        int quizzesAttempted = 0;
        int quizzesScored = 0;
        double quizBestPercentSum = 0.0;

        for (Quiz quiz : publishedQuizzes) {
            List<QuizAttempt> quizAttempts = attemptsByQuizId.getOrDefault(quiz.getId(), List.of());
            if (!quizAttempts.isEmpty()) {
                quizzesAttempted++;
                Double bestPct = quizAttempts.stream()
                        .map(QuizAttempt::getPercentage)
                        .filter(pct -> pct != null)
                        .max(Double::compareTo)
                        .orElse(null);
                if (bestPct != null) {
                    quizzesScored++;
                    quizBestPercentSum += clampPercent(bestPct);
                }
            } else if (isQuizOpen(quiz, now)) {
                pendingTasks.add(new PendingTask(
                        PendingTaskType.QUIZ,
                        quiz.getId(),
                        quiz.getTitle(),
                        course.getId(),
                        course.getCode(),
                        course.getTitle(),
                        quiz.getClosesAt(),
                        false
                ));
            }
        }

        double averageQuizPercent = quizzesScored > 0
                ? roundTwo(quizBestPercentSum / quizzesScored)
                : 0.0;

        double overallPercent = clampPercent(roundTwo(
                averageAssignmentPercent * ASSIGNMENT_WEIGHT + averageQuizPercent * QUIZ_WEIGHT
        ));

        String letterGrade = GradeScale.INSTANCE.letterFor(overallPercent);
        double gradePoint = GradeScale.INSTANCE.gradePointFor(overallPercent);

        int totalPublishedItems = assignmentsTotal + quizzesTotal;
        double completionPercent = totalPublishedItems > 0
                ? roundTwo(((double) (assignmentsSubmitted + quizzesAttempted) / totalPublishedItems) * 100.0)
                : 0.0;

        CourseProgress progress = new CourseProgress(
                course.getId(),
                course.getCode(),
                course.getTitle(),
                course.getCredit(),
                assignmentsTotal,
                assignmentsSubmitted,
                assignmentsGraded,
                quizzesTotal,
                quizzesAttempted,
                averageAssignmentPercent,
                averageQuizPercent,
                overallPercent,
                letterGrade,
                gradePoint,
                completionPercent
        );

        return new CourseSnapshot(progress, pendingTasks);
    }

    private boolean isGradedSubmission(Submission submission) {
        return (submission.getStatus() == SubmissionStatus.GRADED
                || submission.getStatus() == SubmissionStatus.RETURNED)
                && (submission.getFinalMarks() != null || submission.getMarksObtained() != null);
    }

    private boolean isQuizOpen(Quiz quiz, Instant now) {
        boolean afterOpen = quiz.getOpensAt() == null || !now.isBefore(quiz.getOpensAt());
        boolean beforeClose = quiz.getClosesAt() == null || !now.isAfter(quiz.getClosesAt());
        return afterOpen && beforeClose;
    }

    private boolean isAdminOrCourseOwner(Course course, User user) {
        boolean isAdmin = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(role -> role.getName() == RoleName.ADMIN);
        boolean isOwner = course.getTeacher() != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(user.getId());
        return isAdmin || isOwner;
    }

    private double clampPercent(double value) {
        return Math.min(100.0, Math.max(0.0, roundTwo(value)));
    }

    private double roundTwo(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }

    private Course findCourseById(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
    }

    private record CourseSnapshot(CourseProgress progress, List<PendingTask> pendingTasks) {
    }
}
