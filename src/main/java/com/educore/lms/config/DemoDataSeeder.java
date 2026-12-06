package com.educore.lms.config;

import com.educore.lms.admin.UserContentCleaner;
import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.common.util.GradeScale;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseContentCleaner;
import com.educore.lms.course.CourseModule;
import com.educore.lms.course.CourseModuleRepository;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.forum.ForumPost;
import com.educore.lms.forum.ForumThread;
import com.educore.lms.forum.ForumThreadRepository;
import com.educore.lms.forum.ThreadType;
import com.educore.lms.material.Material;
import com.educore.lms.material.MaterialRepository;
import com.educore.lms.material.MaterialType;
import com.educore.lms.notice.Notice;
import com.educore.lms.notice.NoticePriority;
import com.educore.lms.notice.NoticeRepository;
import com.educore.lms.quiz.Question;
import com.educore.lms.quiz.QuestionOption;
import com.educore.lms.quiz.Quiz;
import com.educore.lms.quiz.QuizRepository;
import com.educore.lms.storage.LocalFileStorageAdapter;
import com.educore.lms.storage.StorageService;
import com.educore.lms.storage.StoredFile;
import com.educore.lms.submission.Submission;
import com.educore.lms.submission.SubmissionRepository;
import com.educore.lms.submission.SubmissionStatus;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Seeds a small, realistic demo when the {@code demo} profile is active or {@code SEED_DEMO_DATA=true}:
 * two teachers, four students and two CSE courses, each with modules, lecture notes, two assignments
 * (one graded, one open with an attached brief), a quiz, a notice and a forum question.
 *
 * <p>Every file the demo data refers to is a real PDF uploaded through {@link StorageService}, so all
 * download buttons work. All demo accounts use {@code DEMO_PASSWORD} (default {@code 12345678}).
 * Seeding runs once; later starts only re-create demo files that local disk storage lost on redeploy.
 * Placeholder data from the earlier seeder ({@code *@demo.educore.local}) is removed automatically.
 */
@Slf4j
@Component
@Conditional(DemoDataSeeder.DemoOrSeedEnabledCondition.class)
public class DemoDataSeeder implements CommandLineRunner {

    static final String LEGACY_DEMO_DOMAIN = "@demo.educore.local";

    static final List<Person> TEACHERS = List.of(
            new Person("Rafsan", "rafsan@gmail.com"),
            new Person("Adib", "adib@gmail.com")
    );

    static final List<Person> STUDENTS = List.of(
            new Person("Nurul Absar Shadik", "shadik@gmail.com"),
            new Person("Md. Abu Sufian", "sufian@gmail.com"),
            new Person("Md. Farhaduzzaman Rume", "farhad@gmail.com"),
            new Person("Wajih", "wajih@gmail.com")
    );

    /** Seeding is skipped when this account exists (the demo semester is already in place). */
    static final String MARKER_EMAIL = TEACHERS.getFirst().email();

    private static final List<String> FEEDBACK = List.of(
            "Excellent work. Clear explanation and well-organised report.",
            "Good effort. Add more detail to your analysis next time.",
            "Correct approach, but the results section needs more discussion.",
            "Well done. Your diagrams made the solution easy to follow.",
            "Solid submission. Watch the formatting of your references.",
            "Good understanding of the topic. Some calculations need checking."
    );

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseModuleRepository courseModuleRepository;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final SubmissionRepository submissionRepository;
    private final QuizRepository quizRepository;
    private final NoticeRepository noticeRepository;
    private final ForumThreadRepository forumThreadRepository;
    private final StorageService storageService;
    private final CourseContentCleaner courseContentCleaner;
    private final UserContentCleaner userContentCleaner;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final String demoPassword;

    @SuppressWarnings("java:S107")
    public DemoDataSeeder(
            RoleRepository roleRepository,
            UserRepository userRepository,
            CourseRepository courseRepository,
            CourseModuleRepository courseModuleRepository,
            MaterialRepository materialRepository,
            AssignmentRepository assignmentRepository,
            EnrollmentRepository enrollmentRepository,
            SubmissionRepository submissionRepository,
            QuizRepository quizRepository,
            NoticeRepository noticeRepository,
            ForumThreadRepository forumThreadRepository,
            StorageService storageService,
            CourseContentCleaner courseContentCleaner,
            UserContentCleaner userContentCleaner,
            PasswordEncoder passwordEncoder,
            PlatformTransactionManager transactionManager,
            @Value("${DEMO_PASSWORD:12345678}") String demoPassword
    ) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.courseModuleRepository = courseModuleRepository;
        this.materialRepository = materialRepository;
        this.assignmentRepository = assignmentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.submissionRepository = submissionRepository;
        this.quizRepository = quizRepository;
        this.noticeRepository = noticeRepository;
        this.forumThreadRepository = forumThreadRepository;
        this.storageService = storageService;
        this.courseContentCleaner = courseContentCleaner;
        this.userContentCleaner = userContentCleaner;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.demoPassword = StringUtils.hasText(demoPassword) ? demoPassword : "12345678";
    }

    @Override
    public void run(String... args) {
        try {
            removeLegacyDemoData();
            if (userRepository.existsByEmail(MARKER_EMAIL)) {
                repairMissingDemoFiles();
                log.info("Demo data already present; skipping DemoDataSeeder.");
                return;
            }
            transactionTemplate.executeWithoutResult(status -> seed());
            log.info("DemoDataSeeder completed: {} teachers, {} students, {} courses. Password for all demo accounts: DEMO_PASSWORD.",
                    TEACHERS.size(), STUDENTS.size(), DemoCatalog.COURSES.size());
        } catch (RuntimeException ex) {
            // Demo data must never stop the application from starting
            log.error("DemoDataSeeder failed; the application will start without demo data.", ex);
        }
    }

    // ------------------------------------------------------------------ seeding

    private void seed() {
        Role teacherRole = ensureRole(RoleName.TEACHER);
        Role studentRole = ensureRole(RoleName.STUDENT);
        String encodedPassword = passwordEncoder.encode(demoPassword);

        List<User> teachers = TEACHERS.stream().map(p -> ensureUser(p, teacherRole, encodedPassword)).toList();
        List<User> students = STUDENTS.stream().map(p -> ensureUser(p, studentRole, encodedPassword)).toList();

        Instant now = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        List<DemoCatalog.CourseSeed> seeds = DemoCatalog.COURSES;
        for (int c = 0; c < seeds.size(); c++) {
            DemoCatalog.CourseSeed seed = seeds.get(c);
            if (courseRepository.findByCodeIgnoreCase(seed.code()).isPresent()) {
                log.info("Course {} already exists; demo content for it is skipped.", seed.code());
                continue;
            }
            // Every demo student takes every demo course
            seedCourse(seed, c, teachers.get(seed.teacherIndex()), students, now);
        }
        seedGlobalNotice(now);
    }

    private void seedCourse(DemoCatalog.CourseSeed seed, int courseIndex, User teacher, List<User> students, Instant now) {
        Course course = courseRepository.save(Course.builder()
                .code(seed.code())
                .title(seed.title())
                .description(seed.description())
                .credit(seed.credit())
                .published(true)
                .teacher(teacher)
                .build());

        List<CourseModule> modules = new ArrayList<>();
        for (int m = 0; m < seed.modules().size(); m++) {
            modules.add(courseModuleRepository.save(CourseModule.builder()
                    .title("Week " + (m * 2 + 1) + "-" + (m * 2 + 2) + ": " + seed.modules().get(m))
                    .description(seed.modules().get(m) + " - lectures, readings and practice problems.")
                    .position(m + 1)
                    .course(course)
                    .build()));
        }

        for (int m = 0; m < 1; m++) {
            String topic = seed.modules().get(m);
            String filename = slug(seed.code()) + "-lecture-" + (m + 1) + ".pdf";
            MultipartFile file = DemoFiles.pdfFile(filename, seed.code() + " Lecture " + (m + 1) + ": " + topic,
                    lectureLines(seed, topic, teacher));
            StoredFile stored = storageService.store(file, "materials/course-" + course.getId());
            materialRepository.save(Material.builder()
                    .title("Lecture " + (m + 1) + " Notes: " + topic)
                    .description("Slides and notes from the lecture on " + topic.toLowerCase() + ".")
                    .module(modules.get(m))
                    .type(MaterialType.FILE)
                    .storageKey(stored.storageKey())
                    .originalFileName(stored.originalName())
                    .contentType(stored.contentType())
                    .sizeBytes(stored.size())
                    .fileExtension("pdf")
                    .uploadedBy(teacher)
                    .build());
        }
        materialRepository.save(Material.builder()
                .title(seed.linkTitle())
                .description("Recommended reading for this course.")
                .module(modules.getFirst())
                .type(MaterialType.LINK)
                .externalUrl(seed.linkUrl())
                .fileExtension("link")
                .sizeBytes(0L)
                .uploadedBy(teacher)
                .build());

        Assignment past = saveAssignment(course, seed.assignments().get(0), now.minus(10, ChronoUnit.DAYS),
                true, true, 10.0, true);
        Assignment upcoming = saveAssignment(course, seed.assignments().get(1), now.plus(5, ChronoUnit.DAYS),
                true, true, 5.0, true);

        seedSubmissions(past, upcoming, students, teacher, courseIndex, now);
        seedEnrollments(course, students, now);
        seedQuiz(course, seed.quiz(), now);
        seedNotices(course, seed, teacher, now);
        seedForum(course, seed, teacher, students, now);
    }

    private Assignment saveAssignment(
            Course course,
            DemoCatalog.AssignmentSeed seed,
            Instant dueAt,
            boolean published,
            boolean allowLate,
            double penalty,
            boolean withBrief
    ) {
        Assignment assignment = Assignment.builder()
                .title(seed.title())
                .instructions(seed.instructions())
                .course(course)
                .dueAt(dueAt)
                .maxMarks(100.0)
                .allowLateSubmission(allowLate)
                .latePenaltyPercent(penalty)
                .published(published)
                .build();
        if (withBrief) {
            String filename = slug(seed.title()) + "-brief.pdf";
            StoredFile stored = storageService.store(
                    DemoFiles.pdfFile(filename, course.getCode() + ": " + seed.title(), briefLines(course, seed)),
                    "assignments/course-" + course.getId());
            assignment.setStorageKey(stored.storageKey());
            assignment.setAttachmentFileName(stored.originalName());
            assignment.setAttachmentContentType(stored.contentType());
        }
        return assignmentRepository.save(assignment);
    }

    private void seedSubmissions(Assignment past, Assignment upcoming, List<User> students, User teacher,
                                 int courseIndex, Instant now) {
        // Past assignment: everyone but the last student submitted; all graded, one submitted late
        for (int i = 0; i < students.size() - 1; i++) {
            User student = students.get(i);
            boolean late = i == 2;
            Instant submittedAt = late
                    ? past.getDueAt().plus(20, ChronoUnit.HOURS)
                    : past.getDueAt().minus(1 + (i % 3), ChronoUnit.DAYS);
            double marks = 58 + ((i * 7 + courseIndex * 11) % 40);
            double finalMarks = late
                    ? Math.round(marks * (1.0 - past.getLatePenaltyPercent() / 100.0) * 100.0) / 100.0
                    : marks;
            Submission submission = newSubmission(past, student, submittedAt, late);
            submission.setStatus(SubmissionStatus.GRADED);
            submission.setMarksObtained(marks);
            submission.setFinalMarks(finalMarks);
            submission.setLetterGrade(GradeScale.INSTANCE.letterFor(finalMarks / past.getMaxMarks() * 100.0));
            submission.setFeedback(FEEDBACK.get((i + courseIndex) % FEEDBACK.size()));
            submission.setGradedAt(past.getDueAt().plus(2, ChronoUnit.DAYS));
            submission.setGradedBy(teacher);
            submissionRepository.save(submission);
        }
        // Upcoming assignment: one early submission waiting to be graded
        for (int i = 0; i < Math.min(1, students.size()); i++) {
            submissionRepository.save(newSubmission(upcoming, students.get(i),
                    now.minus(1 + i, ChronoUnit.DAYS).minus(3, ChronoUnit.HOURS), false));
        }
    }

    private Submission newSubmission(Assignment assignment, User student, Instant submittedAt, boolean late) {
        String firstName = student.getFullName().replaceFirst("^(Md\\.|Dr\\.)\\s*", "").split("\\s+")[0];
        String filename = slug(firstName) + "-" + slug(assignment.getTitle()) + ".pdf";
        StoredFile stored = storageService.store(
                DemoFiles.pdfFile(filename, assignment.getTitle() + " - Submission", List.of(
                        "Course: " + assignment.getCourse().getCode() + " " + assignment.getCourse().getTitle(),
                        "Student: " + student.getFullName() + " (" + student.getEmail() + ")",
                        "",
                        "1. Introduction",
                        "This report presents my solution to \"" + assignment.getTitle() + "\".",
                        "",
                        "2. Approach",
                        "I followed the steps given in the assignment brief and tested each part separately.",
                        "",
                        "3. Results and Discussion",
                        "The implementation works for all provided test cases. Edge cases are discussed below.",
                        "",
                        "4. Conclusion",
                        "The assignment helped me understand the topic in practice."
                )),
                "submissions/assignment-" + assignment.getId());
        return Submission.builder()
                .assignment(assignment)
                .student(student)
                .storageKey(stored.storageKey())
                .originalFileName(stored.originalName())
                .contentType(stored.contentType())
                .submittedAt(submittedAt)
                .late(late)
                .status(SubmissionStatus.SUBMITTED)
                .build();
    }

    private void seedEnrollments(Course course, List<User> students, Instant now) {
        for (int i = 0; i < students.size(); i++) {
            enrollmentRepository.save(Enrollment.builder()
                    .student(students.get(i))
                    .course(course)
                    .enrolledAt(now.minus(40 - i, ChronoUnit.DAYS))
                    .status(EnrollmentStatus.ACTIVE)
                    .build());
        }
    }

    private void seedQuiz(Course course, DemoCatalog.QuizSeed seed, Instant now) {
        Quiz quiz = Quiz.builder()
                .title(seed.title())
                .instructions("Answer all questions. You have 20 minutes and two attempts; your best score counts.")
                .course(course)
                .opensAt(now.minus(2, ChronoUnit.DAYS))
                .closesAt(now.plus(7, ChronoUnit.DAYS))
                .timeLimitMinutes(20)
                .maxAttempts(2)
                .published(true)
                .build();
        for (int q = 0; q < seed.questions().size(); q++) {
            DemoCatalog.QuestionSeed qs = seed.questions().get(q);
            Question question = Question.builder()
                    .quiz(quiz)
                    .text(qs.text())
                    .type(qs.type())
                    .marks(qs.marks())
                    .position(q + 1)
                    .build();
            for (int o = 0; o < qs.options().size(); o++) {
                DemoCatalog.OptionSeed os = qs.options().get(o);
                question.getOptions().add(QuestionOption.builder()
                        .question(question)
                        .text(os.text())
                        .correct(os.correct())
                        .position(o + 1)
                        .build());
            }
            quiz.getQuestions().add(question);
        }
        quizRepository.save(quiz);
    }

    private void seedNotices(Course course, DemoCatalog.CourseSeed seed, User teacher, Instant now) {
        noticeRepository.save(Notice.builder()
                .title("Welcome to " + seed.code() + " " + seed.title())
                .content("Welcome to the course! Lecture notes are in the Modules section and the first quiz is now open. "
                        + "Please introduce yourself in the forum and bring questions to class.")
                .course(course)
                .author(teacher)
                .pinned(true)
                .priority(NoticePriority.NORMAL)
                .publishedAt(now.minus(30, ChronoUnit.DAYS))
                .build());
    }

    private void seedGlobalNotice(Instant now) {
        userRepository.findAll().stream()
                .filter(u -> u.getRoles() != null && u.getRoles().stream().anyMatch(r -> r.getName() == RoleName.ADMIN))
                .findFirst()
                .ifPresent(admin -> noticeRepository.save(Notice.builder()
                        .title("Mid-term examinations start next week")
                        .content("The mid-term schedule has been published. Check each course's notices for room "
                                + "and time details, and contact your course teacher if you have a clash.")
                        .author(admin)
                        .pinned(true)
                        .priority(NoticePriority.URGENT)
                        .publishedAt(now.minus(2, ChronoUnit.DAYS))
                        .expiresAt(now.plus(14, ChronoUnit.DAYS))
                        .build()));
    }

    private void seedForum(Course course, DemoCatalog.CourseSeed seed, User teacher, List<User> students, Instant now) {
        if (students.size() < 2) {
            return;
        }
        Instant asked = now.minus(4, ChronoUnit.DAYS);
        ForumThread question = ForumThread.builder()
                .course(course)
                .author(students.get(0))
                .title(seed.forumQuestion())
                .body(seed.forumQuestionBody())
                .type(ThreadType.QUESTION)
                .resolved(true)
                .lastActivityAt(asked.plus(5, ChronoUnit.HOURS))
                .build();
        question.getPosts().add(ForumPost.builder()
                .thread(question).author(teacher).body(seed.forumAnswer()).acceptedAnswer(true).build());
        question.getPosts().add(ForumPost.builder()
                .thread(question).author(students.get(1))
                .body("Thanks, this cleared it up for me too. The example from the lecture notes helps.").build());
        forumThreadRepository.save(question);
    }

    // ------------------------------------------------------------------ maintenance

    /** Removes the placeholder accounts and "Computer Science Topic N" courses of the earlier demo seeder. */
    private void removeLegacyDemoData() {
        List<Long> legacyUserIds = userRepository.findByEmailEndingWithIgnoreCase(LEGACY_DEMO_DOMAIN).stream()
                .map(User::getId)
                .toList();
        if (legacyUserIds.isEmpty()) {
            return;
        }
        log.info("Removing {} legacy demo accounts and their courses.", legacyUserIds.size());
        for (Long userId : legacyUserIds) {
            inNewTransaction(() -> {
                courseRepository.findByTeacherId(userId).forEach(courseContentCleaner::deleteCourse);
                return null;
            });
        }
        for (Long userId : legacyUserIds) {
            try {
                inNewTransaction(() -> {
                    userRepository.findById(userId).ifPresent(userContentCleaner::deleteUser);
                    return null;
                });
            } catch (RuntimeException ex) {
                log.warn("Could not delete legacy demo user {}; disabling it instead: {}", userId, ex.getMessage());
                inNewTransaction(() -> {
                    userRepository.findById(userId).ifPresent(u -> u.setEnabled(false));
                    return null;
                });
            }
        }
    }

    /**
     * Local disk storage is wiped on redeploy when no persistent volume is mounted, while the database
     * keeps the file references. Re-create any demo file that has gone missing so downloads keep working.
     */
    private void repairMissingDemoFiles() {
        if (!(storageService instanceof LocalFileStorageAdapter)) {
            return;
        }
        inNewTransaction(() -> {
            int repaired = 0;
            for (DemoCatalog.CourseSeed seed : DemoCatalog.COURSES) {
                Course course = courseRepository.findByCodeIgnoreCase(seed.code()).orElse(null);
                if (course == null || course.getTeacher() == null
                        || TEACHERS.stream().noneMatch(t -> t.email().equalsIgnoreCase(course.getTeacher().getEmail()))) {
                    continue;
                }
                repaired += repairCourseFiles(course);
            }
            if (repaired > 0) {
                log.info("Re-created {} missing demo files.", repaired);
            }
            return null;
        });
    }

    private int repairCourseFiles(Course course) {
        int repaired = 0;
        for (CourseModule module : courseModuleRepository.findByCourseIdOrderByPositionAsc(course.getId())) {
            for (Material material : materialRepository.findByModuleIdOrderByCreatedAtAsc(module.getId())) {
                if (material.getType() == MaterialType.FILE && isMissing(material.getStorageKey())) {
                    StoredFile stored = storageService.store(DemoFiles.pdfFile(
                            fileName(material.getOriginalFileName(), "lecture-notes.pdf"), material.getTitle(),
                            List.of(course.getCode() + " " + course.getTitle(), "", material.getDescription())),
                            "materials/course-" + course.getId());
                    material.setStorageKey(stored.storageKey());
                    repaired++;
                }
            }
        }
        for (Assignment assignment : assignmentRepository.findByCourseIdOrderByDueAtAsc(course.getId())) {
            if (StringUtils.hasText(assignment.getStorageKey()) && isMissing(assignment.getStorageKey())) {
                StoredFile stored = storageService.store(DemoFiles.pdfFile(
                        fileName(assignment.getAttachmentFileName(), "assignment-brief.pdf"),
                        course.getCode() + ": " + assignment.getTitle(),
                        List.of(assignment.getInstructions())), "assignments/course-" + course.getId());
                assignment.setStorageKey(stored.storageKey());
                repaired++;
            }
            for (Submission submission : submissionRepository.findByAssignmentIdOrderBySubmittedAtDesc(assignment.getId())) {
                if (isMissing(submission.getStorageKey())) {
                    StoredFile stored = storageService.store(DemoFiles.pdfFile(
                            fileName(submission.getOriginalFileName(), "submission.pdf"),
                            assignment.getTitle() + " - Submission",
                            List.of("Student: " + submission.getStudent().getFullName())),
                            "submissions/assignment-" + assignment.getId());
                    submission.setStorageKey(stored.storageKey());
                    repaired++;
                }
            }
        }
        return repaired;
    }

    private boolean isMissing(String storageKey) {
        if (!StringUtils.hasText(storageKey)) {
            return false;
        }
        try {
            storageService.load(storageKey);
            return false;
        } catch (ResourceNotFoundException ex) {
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------ helpers

    private <T> T inNewTransaction(Supplier<T> work) {
        return transactionTemplate.execute(status -> work.get());
    }

    private Role ensureRole(RoleName roleName) {
        return roleRepository.findByName(roleName)
                .orElseGet(() -> roleRepository.save(Role.builder().name(roleName).build()));
    }

    /** Re-uses an account that already exists (its password is left unchanged). */
    private User ensureUser(Person person, Role role, String encodedPassword) {
        return userRepository.findByEmail(person.email()).orElseGet(() -> userRepository.save(User.builder()
                .fullName(person.name())
                .email(person.email())
                .password(encodedPassword)
                .enabled(true)
                .roles(Set.of(role))
                .build()));
    }

    private List<String> lectureLines(DemoCatalog.CourseSeed seed, String topic, User teacher) {
        return List.of(
                seed.code() + " " + seed.title() + " - " + teacher.getFullName(),
                "",
                "Learning outcomes",
                "- Explain the key ideas behind " + topic.toLowerCase() + ".",
                "- Apply them to small, worked examples.",
                "- Compare the main approaches and their trade-offs.",
                "",
                "Lecture outline",
                "1. Motivation and real-world examples",
                "2. Core concepts and definitions",
                "3. Worked example from the textbook",
                "4. Common mistakes and how to avoid them",
                "",
                "Practice: attempt the end-of-chapter problems before the next class."
        );
    }

    private List<String> briefLines(Course course, DemoCatalog.AssignmentSeed seed) {
        return List.of(
                course.getCode() + " " + course.getTitle(),
                "",
                "Task",
                seed.instructions(),
                "",
                "Deliverables",
                "- A single PDF report (maximum 8 pages) including your answers and screenshots.",
                "- Source code, if any, as an appendix or a link to your repository.",
                "",
                "Marking (100 marks)",
                "- Correctness: 50   - Explanation: 30   - Presentation: 20",
                "",
                "Academic honesty: discuss ideas with classmates, but write your own solution."
        );
    }

    private static String fileName(String preferred, String fallback) {
        return StringUtils.hasText(preferred) ? preferred : fallback;
    }

    static String slug(String text) {
        String slug = text.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        return slug.isEmpty() ? "file" : slug;
    }

    record Person(String name, String email) {
    }

    static class DemoOrSeedEnabledCondition extends AnyNestedCondition {

        DemoOrSeedEnabledCondition() {
            super(ConfigurationPhase.REGISTER_BEAN);
        }

        @Profile("demo")
        static class DemoProfile {
        }

        @ConditionalOnProperty(name = "SEED_DEMO_DATA", havingValue = "true")
        static class SeedDemoDataEnv {
        }
    }
}
