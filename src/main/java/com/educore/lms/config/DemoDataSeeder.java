package com.educore.lms.config;

import com.educore.lms.assignment.Assignment;
import com.educore.lms.assignment.AssignmentRepository;
import com.educore.lms.common.util.GradeScale;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseModule;
import com.educore.lms.course.CourseModuleRepository;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.material.Material;
import com.educore.lms.material.MaterialRepository;
import com.educore.lms.material.MaterialType;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds demo teachers, students, courses, modules, link materials, assignments, enrollments,
 * and graded submissions when the {@code demo} profile is active or {@code SEED_DEMO_DATA=true}.
 */
@Slf4j
@Component
@Conditional(DemoDataSeeder.DemoOrSeedEnabledCondition.class)
public class DemoDataSeeder implements CommandLineRunner {

    private static final List<CourseSeed> FEATURED_COURSES = List.of(
            new CourseSeed("CSE 3220", "Software Engineering Lab", "Hands-on design patterns, REST APIs, and testing."),
            new CourseSeed("CSE 3201", "Operating Systems", "Processes, threads, scheduling, memory management, and file systems."),
            new CourseSeed("CSE 3205", "Computer Networks", "TCP/IP, routing protocols, congestion control, and network security.")
    );

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseModuleRepository courseModuleRepository;
    private final MaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final SubmissionRepository submissionRepository;
    private final PasswordEncoder passwordEncoder;
    private final String demoPassword;

    public DemoDataSeeder(
            RoleRepository roleRepository,
            UserRepository userRepository,
            CourseRepository courseRepository,
            CourseModuleRepository courseModuleRepository,
            MaterialRepository materialRepository,
            AssignmentRepository assignmentRepository,
            EnrollmentRepository enrollmentRepository,
            SubmissionRepository submissionRepository,
            PasswordEncoder passwordEncoder,
            @Value("${DEMO_PASSWORD:}") String demoPassword
    ) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.courseModuleRepository = courseModuleRepository;
        this.materialRepository = materialRepository;
        this.assignmentRepository = assignmentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.submissionRepository = submissionRepository;
        this.passwordEncoder = passwordEncoder;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (demoPassword == null || demoPassword.isBlank()) {
            log.warn("DEMO_PASSWORD is not set; skipping DemoDataSeeder.");
            return;
        }
        if (courseRepository.count() >= 30) {
            log.info("Demo data already present (>= 30 courses); skipping DemoDataSeeder.");
            return;
        }

        Role teacherRole = ensureRole(RoleName.TEACHER);
        Role studentRole = ensureRole(RoleName.STUDENT);

        List<User> teachers = seedUsers("Teacher", "teacher", 5, teacherRole);
        List<User> students = seedUsers("Student", "student", 20, studentRole);

        List<Course> courses = seedCoursesWithContent(teachers);
        seedEnrollmentsAndSubmissions(courses, students);

        log.info("DemoDataSeeder completed: {} teachers, {} students, {} courses.",
                teachers.size(), students.size(), courses.size());
    }

    private Role ensureRole(RoleName roleName) {
        return roleRepository.findByName(roleName)
                .orElseGet(() -> roleRepository.save(Role.builder().name(roleName).build()));
    }

    private List<User> seedUsers(String prefix, String emailPrefix, int count, Role role) {
        List<User> users = new ArrayList<>();
        String encoded = passwordEncoder.encode(demoPassword);
        for (int i = 1; i <= count; i++) {
            String email = emailPrefix + i + "@demo.educore.local";
            int index = i;
            User user = userRepository.findByEmail(email).orElseGet(() -> userRepository.save(User.builder()
                    .fullName("Demo " + prefix + " " + index)
                    .email(email)
                    .password(encoded)
                    .enabled(true)
                    .roles(Set.of(role))
                    .build()));
            users.add(user);
        }
        return users;
    }

    private List<Course> seedCoursesWithContent(List<User> teachers) {
        List<Course> courses = new ArrayList<>();
        Instant now = Instant.now();

        for (int i = 0; i < 30; i++) {
            CourseSeed seed = i < FEATURED_COURSES.size()
                    ? FEATURED_COURSES.get(i)
                    : new CourseSeed(
                            "CSE " + (3206 + i),
                            "Computer Science Topic " + (i + 1),
                            "Core undergraduate computer science coursework and labs."
                    );
            User teacher = teachers.get(i % teachers.size());

            Course course = courseRepository.findByCodeIgnoreCase(seed.code()).orElseGet(() -> {
                Course created = courseRepository.save(Course.builder()
                        .code(seed.code())
                        .title(seed.title())
                        .description(seed.description())
                        .credit(3.0)
                        .published(true)
                        .teacher(teacher)
                        .build());

                CourseModule mod1 = courseModuleRepository.save(CourseModule.builder()
                        .title("Week 1: Foundations")
                        .description("Core concepts and setup")
                        .position(1)
                        .course(created)
                        .build());

                courseModuleRepository.save(CourseModule.builder()
                        .title("Week 2: Applied Practice")
                        .description("Case studies and exercises")
                        .position(2)
                        .course(created)
                        .build());

                materialRepository.save(Material.builder()
                        .title(seed.code() + " Reference Guide")
                        .description("External reading link")
                        .module(mod1)
                        .type(MaterialType.LINK)
                        .externalUrl("https://docs.educore.local/courses/" + seed.code().toLowerCase().replace(" ", "-"))
                        .fileExtension("link")
                        .sizeBytes(0L)
                        .uploadedBy(teacher)
                        .build());

                assignmentRepository.save(Assignment.builder()
                        .title(seed.code() + " Assignment 1")
                        .instructions("Complete the foundational exercises and submit a PDF report.")
                        .course(created)
                        .dueAt(now.plus(7, ChronoUnit.DAYS))
                        .maxMarks(100.0)
                        .allowLateSubmission(true)
                        .latePenaltyPercent(10.0)
                        .published(true)
                        .build());

                assignmentRepository.save(Assignment.builder()
                        .title(seed.code() + " Assignment 2")
                        .instructions("Implement the lab project and upload your source archive.")
                        .course(created)
                        .dueAt(now.plus(14, ChronoUnit.DAYS))
                        .maxMarks(100.0)
                        .allowLateSubmission(false)
                        .latePenaltyPercent(0.0)
                        .published(true)
                        .build());

                return created;
            });
            courses.add(course);
        }
        return courses;
    }

    private void seedEnrollmentsAndSubmissions(List<Course> courses, List<User> students) {
        Instant now = Instant.now();
        for (int cIdx = 0; cIdx < courses.size(); cIdx++) {
            Course course = courses.get(cIdx);
            List<Assignment> courseAssignments = assignmentRepository.findByCourseIdOrderByDueAtAsc(course.getId());
            Assignment firstAssignment = courseAssignments.isEmpty() ? null : courseAssignments.getFirst();

            for (int sOffset = 0; sOffset < 4; sOffset++) {
                User student = students.get((cIdx + sOffset) % students.size());
                if (enrollmentRepository.findByStudentIdAndCourseId(student.getId(), course.getId()).isEmpty()) {
                    enrollmentRepository.save(Enrollment.builder()
                            .student(student)
                            .course(course)
                            .enrolledAt(now.minus(5, ChronoUnit.DAYS))
                            .status(EnrollmentStatus.ACTIVE)
                            .build());
                }

                if (cIdx < 5 && sOffset < 3 && firstAssignment != null
                        && submissionRepository.findByAssignmentIdAndStudentId(firstAssignment.getId(), student.getId()).isEmpty()) {
                    double score = 75.0 + (sOffset * 8.0);
                    String letter = GradeScale.INSTANCE.letterFor(score);
                    submissionRepository.save(Submission.builder()
                            .assignment(firstAssignment)
                            .student(student)
                            .storageKey("demo/submissions/" + course.getId() + "/" + student.getId() + ".pdf")
                            .originalFileName("submission_" + student.getId() + ".pdf")
                            .contentType("application/pdf")
                            .submittedAt(now.minus(1, ChronoUnit.DAYS))
                            .late(false)
                            .status(SubmissionStatus.GRADED)
                            .marksObtained(score)
                            .finalMarks(score)
                            .letterGrade(letter)
                            .feedback("Good work on " + firstAssignment.getTitle())
                            .gradedAt(now)
                            .gradedBy(course.getTeacher())
                            .build());
                }
            }
        }
    }

    private record CourseSeed(String code, String title, String description) {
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
