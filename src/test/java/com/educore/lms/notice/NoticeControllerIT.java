package com.educore.lms.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.Enrollment;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.AppNotificationRepository;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class NoticeControllerIT {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final NoticeRepository noticeRepository;
    private final AppNotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;

    private User admin;
    private User teacher;
    private User student;
    private Course course;

    NoticeControllerIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            NoticeRepository noticeRepository,
            AppNotificationRepository notificationRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.noticeRepository = noticeRepository;
        this.notificationRepository = notificationRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        noticeRepository.deleteAll();

        Role adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.ADMIN).build()));
        Role teacherRole = roleRepository.findByName(RoleName.TEACHER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.TEACHER).build()));
        Role studentRole = roleRepository.findByName(RoleName.STUDENT)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.STUDENT).build()));

        admin = userRepository.findByEmail("notice.admin@test.educore.local")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Notice Admin")
                        .email("notice.admin@test.educore.local")
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(adminRole))
                        .build()));

        teacher = userRepository.findByEmail("notice.teacher@test.educore.local")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Notice Teacher")
                        .email("notice.teacher@test.educore.local")
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(teacherRole))
                        .build()));

        student = userRepository.findByEmail("notice.student@test.educore.local")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Notice Student")
                        .email("notice.student@test.educore.local")
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(studentRole))
                        .build()));

        course = courseRepository.findByCodeIgnoreCase("NOTICE101")
                .orElseGet(() -> courseRepository.save(Course.builder()
                        .code("NOTICE101")
                        .title("Operating Systems")
                        .credit(3.0)
                        .published(true)
                        .teacher(teacher)
                        .build()));

        if (enrollmentRepository.findByStudentIdAndCourseId(student.getId(), course.getId()).isEmpty()) {
            enrollmentRepository.save(Enrollment.builder()
                    .student(student)
                    .course(course)
                    .enrolledAt(Instant.now())
                    .status(EnrollmentStatus.ACTIVE)
                    .build());
        }
    }

    @AfterEach
    void tearDown() {
        notificationRepository.deleteAll();
        noticeRepository.deleteAll();
    }

    @Test
    @WithMockUser(username = "notice.admin@test.educore.local", roles = "ADMIN")
    void createGlobalNotice_asAdmin_returns201AndNotifiesUsers() throws Exception {
        NoticeRequest request = new NoticeRequest(
                "Semester Start",
                "Classes begin Monday.",
                NoticePriority.URGENT,
                true,
                Instant.now().plus(7, ChronoUnit.DAYS)
        );

        mockMvc.perform(post("/api/notices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.title").value("Semester Start"))
                .andExpect(jsonPath("$.courseId").isEmpty())
                .andExpect(jsonPath("$.pinned").value(true));

        assertThat(notificationRepository.countByRecipientEmailAndReadFalse(student.getEmail())).isEqualTo(1L);
    }

    @Test
    @WithMockUser(username = "notice.teacher@test.educore.local", roles = "TEACHER")
    void createGlobalNotice_asTeacher_returns403() throws Exception {
        NoticeRequest request = new NoticeRequest("Global Attempt", "Content", NoticePriority.NORMAL, false, null);

        mockMvc.perform(post("/api/notices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "notice.teacher@test.educore.local", roles = "TEACHER")
    void courseNoticeLifecycle_asOwnerTeacher_succeeds() throws Exception {
        NoticeRequest createReq = new NoticeRequest(
                "Assignment 1 Posted",
                "Check the syllabus.",
                NoticePriority.IMPORTANT,
                false,
                null
        );

        MvcResult result = mockMvc.perform(post("/api/courses/{courseId}/notices", course.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.courseId").value(course.getId()))
                .andReturn();

        Long noticeId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(patch("/api/notices/{id}/pin", noticeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pinned").value(true));

        NoticeRequest updateReq = new NoticeRequest(
                "Assignment 1 Updated",
                "Deadline extended.",
                NoticePriority.URGENT,
                true,
                null
        );

        mockMvc.perform(put("/api/notices/{id}", noticeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Assignment 1 Updated"))
                .andExpect(jsonPath("$.priority").value("URGENT"));

        mockMvc.perform(delete("/api/notices/{id}", noticeId))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "notice.student@test.educore.local", roles = "STUDENT")
    void getMyNotices_asStudent_ordersPinnedFirstAndHidesExpired() throws Exception {
        Instant now = Instant.now();

        noticeRepository.save(Notice.builder()
                .title("Regular Course Notice")
                .content("Body 1")
                .course(course)
                .author(teacher)
                .pinned(false)
                .priority(NoticePriority.NORMAL)
                .publishedAt(now.minus(1, ChronoUnit.HOURS))
                .build());

        noticeRepository.save(Notice.builder()
                .title("Pinned Global Notice")
                .content("Body 2")
                .course(null)
                .author(admin)
                .pinned(true)
                .priority(NoticePriority.IMPORTANT)
                .publishedAt(now.minus(3, ChronoUnit.HOURS))
                .build());

        noticeRepository.save(Notice.builder()
                .title("Expired Notice")
                .content("Body 3")
                .course(null)
                .author(admin)
                .pinned(true)
                .priority(NoticePriority.URGENT)
                .publishedAt(now.minus(2, ChronoUnit.HOURS))
                .expiresAt(now.minus(5, ChronoUnit.MINUTES))
                .build());

        mockMvc.perform(get("/api/notices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].title").value("Pinned Global Notice"))
                .andExpect(jsonPath("$[1].title").value("Regular Course Notice"));
    }

    @Test
    void createCourseNotice_asTeacherWithJwt_returns201AndNotifiesEnrolledStudent() throws Exception {
        String teacherAuth = "Bearer " + loginAndGetToken(teacher.getEmail());
        String studentAuth = "Bearer " + loginAndGetToken(student.getEmail());
        NoticeRequest request = new NoticeRequest(
                "Lab moved to Room 204",
                "This week's lab takes place in Room 204.",
                NoticePriority.NORMAL,
                false,
                null
        );

        mockMvc.perform(post("/api/courses/{courseId}/notices", course.getId())
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.courseId").value(course.getId()))
                .andExpect(jsonPath("$.title").value("Lab moved to Room 204"));

        mockMvc.perform(get("/api/notifications/me/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    @WithMockUser(username = "notice.teacher@test.educore.local", roles = "TEACHER")
    void getArchivedNotices_asTeacher_returns200WithOwnCourseExpiredNewestFirst() throws Exception {
        Instant now = Instant.now();

        User otherTeacher = userRepository.findByEmail("notice.other.teacher@test.educore.local")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Other Notice Teacher")
                        .email("notice.other.teacher@test.educore.local")
                        .password(passwordEncoder.encode("Password123"))
                        .roles(Set.of(roleRepository.findByName(RoleName.TEACHER).orElseThrow()))
                        .build()));

        Course otherCourse = courseRepository.findByCodeIgnoreCase("NOTICE202")
                .orElseGet(() -> courseRepository.save(Course.builder()
                        .code("NOTICE202")
                        .title("Other Course")
                        .credit(3.0)
                        .published(true)
                        .teacher(otherTeacher)
                        .build()));

        noticeRepository.save(Notice.builder()
                .title("Older Expired Own")
                .content("Body 1")
                .course(course)
                .author(teacher)
                .pinned(true)
                .priority(NoticePriority.NORMAL)
                .publishedAt(now.minus(5, ChronoUnit.DAYS))
                .expiresAt(now.minus(2, ChronoUnit.DAYS))
                .build());

        noticeRepository.save(Notice.builder()
                .title("Newer Expired Own")
                .content("Body 2")
                .course(course)
                .author(teacher)
                .pinned(false)
                .priority(NoticePriority.IMPORTANT)
                .publishedAt(now.minus(1, ChronoUnit.DAYS))
                .expiresAt(now.minus(1, ChronoUnit.HOURS))
                .build());

        noticeRepository.save(Notice.builder()
                .title("Active Own Notice")
                .content("Body 3")
                .course(course)
                .author(teacher)
                .publishedAt(now.minus(2, ChronoUnit.HOURS))
                .expiresAt(now.plus(2, ChronoUnit.DAYS))
                .build());

        noticeRepository.save(Notice.builder()
                .title("Other Teacher Expired")
                .content("Body 4")
                .course(otherCourse)
                .author(otherTeacher)
                .publishedAt(now.minus(1, ChronoUnit.HOURS))
                .expiresAt(now.minus(10, ChronoUnit.MINUTES))
                .build());

        noticeRepository.save(Notice.builder()
                .title("Global Expired")
                .content("Body 5")
                .course(null)
                .author(admin)
                .publishedAt(now.minus(1, ChronoUnit.HOURS))
                .expiresAt(now.minus(10, ChronoUnit.MINUTES))
                .build());

        mockMvc.perform(get("/api/notices/archived"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].title").value("Newer Expired Own"))
                .andExpect(jsonPath("$[1].title").value("Older Expired Own"));
    }

    @Test
    @WithMockUser(username = "notice.student@test.educore.local", roles = "STUDENT")
    void getArchivedNotices_asStudent_returns403() throws Exception {
        mockMvc.perform(get("/api/notices/archived"))
                .andExpect(status().isForbidden());
    }

    private String loginAndGetToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "Password123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
