package com.educore.lms.forum;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.not;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.support.ItFixtures;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.RoleRepository;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class ForumControllerIT {

    private static final String TEACHER_EMAIL = "forum.teacher@test.educore.local";
    private static final String STUDENT_EMAIL = "forum.student@test.educore.local";

    private final MockMvc mockMvc;
    private final ItFixtures fixtures;
    private final ForumThreadRepository threadRepository;

    private Course course;

    ForumControllerIT(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RoleRepository roleRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            PasswordEncoder passwordEncoder,
            ForumThreadRepository threadRepository
    ) {
        this.mockMvc = mockMvc;
        this.fixtures = new ItFixtures(mockMvc, objectMapper, userRepository, roleRepository,
                courseRepository, enrollmentRepository, passwordEncoder);
        this.threadRepository = threadRepository;
    }

    @BeforeEach
    void setUp() {
        User teacher = fixtures.user(TEACHER_EMAIL, "Forum Teacher", RoleName.TEACHER);
        User student = fixtures.user(STUDENT_EMAIL, "Forum Student", RoleName.STUDENT);
        course = fixtures.course("FORUMIT101", "Computer Networks", teacher);
        fixtures.enroll(student, course);
    }

    @AfterEach
    void tearDown() {
        // Posts cascade from their thread.
        threadRepository.deleteAll(threadRepository.findAll().stream()
                .filter(thread -> thread.getCourse().getId().equals(course.getId()))
                .toList());
    }

    @Test
    void acceptAnswer_teacherAcceptsReplyOnStudentQuestion_resolvesThread() throws Exception {
        String studentAuth = fixtures.bearer(STUDENT_EMAIL);
        String teacherAuth = fixtures.bearer(TEACHER_EMAIL);

        long threadId = createQuestionThread(studentAuth, "What does TCP's three-way handshake do?");

        MvcResult reply = mockMvc.perform(post("/api/threads/{id}/posts", threadId)
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(new PostRequest("It synchronises sequence numbers: SYN, SYN-ACK, ACK."))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.acceptedAnswer").value(false))
                .andReturn();
        long postId = fixtures.json(reply).get("id").asLong();

        mockMvc.perform(patch("/api/posts/{id}/accept", postId)
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedAnswer").value(true));

        mockMvc.perform(get("/api/threads/{id}", threadId)
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolved").value(true))
                .andExpect(jsonPath("$.posts[0].id").value(postId))
                .andExpect(jsonPath("$.posts[0].acceptedAnswer").value(true));
    }

    @Test
    void addPost_threadLockedByTeacher_returns400() throws Exception {
        String studentAuth = fixtures.bearer(STUDENT_EMAIL);
        String teacherAuth = fixtures.bearer(TEACHER_EMAIL);

        long threadId = createQuestionThread(studentAuth, "Is UDP reliable?");

        mockMvc.perform(patch("/api/threads/{id}/lock", threadId)
                        .param("locked", "true")
                        .header(HttpHeaders.AUTHORIZATION, teacherAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locked").value(true));

        mockMvc.perform(post("/api/threads/{id}/posts", threadId)
                        .header(HttpHeaders.AUTHORIZATION, studentAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(new PostRequest("One more question..."))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/threads/{id}", threadId)
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posts.length()").value(0));
    }

    @Test
    void getCourseThreads_withSearch_matchesTitleOrBodyCaseInsensitivelyWithUnresolvedAndPaging() throws Exception {
        String studentAuth = fixtures.bearer(STUDENT_EMAIL);

        createQuestionThread(studentAuth, "Routing tables explained", "What does each column mean?");
        createQuestionThread(studentAuth, "Subnet masks", "How does a /26 mask affect ROUTING?");
        long resolvedId = createQuestionThread(studentAuth, "Routing loops", "Why do loops happen?");
        createQuestionThread(studentAuth, "Firewalls", "How do iptables rules work?");
        threadRepository.findById(resolvedId).ifPresent(thread -> {
            thread.setResolved(true);
            threadRepository.save(thread);
        });

        // Title or body, any case: 3 matches; "Firewalls" is excluded.
        mockMvc.perform(get("/api/courses/{courseId}/threads", course.getId())
                        .param("search", "rOuTiNg")
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder(
                        "Routing tables explained", "Subnet masks", "Routing loops")));

        // Combined with unresolved=true and paging: 2 matches, one per page.
        mockMvc.perform(get("/api/courses/{courseId}/threads", course.getId())
                        .param("search", "routing")
                        .param("unresolved", "true")
                        .param("page", "0")
                        .param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title", not("Routing loops")));

        // LIKE wildcards in the search text are matched literally.
        mockMvc.perform(get("/api/courses/{courseId}/threads", course.getId())
                        .param("search", "%")
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    private long createQuestionThread(String auth, String title) throws Exception {
        return createQuestionThread(auth, title, "Could someone explain this?");
    }

    private long createQuestionThread(String auth, String title, String body) throws Exception {
        ThreadRequest request = new ThreadRequest(title, body, ThreadType.QUESTION);
        MvcResult created = mockMvc.perform(post("/api/courses/{courseId}/threads", course.getId())
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fixtures.toJson(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.resolved").value(false))
                .andReturn();
        return fixtures.json(created).get("id").asLong();
    }
}
