package com.educore.lms.forum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class ForumServiceTest {

    @Mock
    private ForumThreadRepository threadRepository;

    @Mock
    private ForumPostRepository postRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private NotificationService notificationService;

    private ForumService forumService;

    private User teacher;
    private User threadAuthor;
    private User otherStudent;
    private User outsider;
    private Course course;
    private ForumThread thread;

    @BeforeEach
    void setUp() {
        forumService = new ForumService(
                threadRepository,
                postRepository,
                courseRepository,
                enrollmentRepository,
                userRepository,
                notificationService,
                new ForumMapper()
        );

        Role teacherRole = Role.builder().name(RoleName.TEACHER).build();
        Role studentRole = Role.builder().name(RoleName.STUDENT).build();

        teacher = user(10L, "Prof. Ada Lovelace", "ada@educore.edu", teacherRole);
        threadAuthor = user(30L, "Alice Student", "alice@educore.edu", studentRole);
        otherStudent = user(31L, "Bob Student", "bob@educore.edu", studentRole);
        outsider = user(32L, "Eve Outsider", "eve@educore.edu", studentRole);

        course = Course.builder()
                .code("CSE3200")
                .title("Operating Systems")
                .credit(3.0)
                .published(true)
                .teacher(teacher)
                .build();
        course.setId(100L);

        thread = ForumThread.builder()
                .course(course)
                .author(threadAuthor)
                .title("Deadlock vs starvation?")
                .body("What is the practical difference?")
                .type(ThreadType.QUESTION)
                .lastActivityAt(Instant.now())
                .build();
        thread.setId(500L);
    }

    @Test
    void addPost_byNonEnrolledStudent_throwsForbidden() {
        when(threadRepository.findById(500L)).thenReturn(Optional.of(thread));
        when(userRepository.findByEmail("eve@educore.edu")).thenReturn(Optional.of(outsider));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(32L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(false);

        assertThatThrownBy(() -> forumService.addPost(500L, new PostRequest("Me too!"), "eve@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(postRepository, never()).save(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    void addPost_toLockedThread_throwsBadRequest() {
        thread.setLocked(true);
        when(threadRepository.findById(500L)).thenReturn(Optional.of(thread));
        when(userRepository.findByEmail("bob@educore.edu")).thenReturn(Optional.of(otherStudent));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(31L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);

        assertThatThrownBy(() -> forumService.addPost(500L, new PostRequest("Late reply"), "bob@educore.edu"))
                .isInstanceOf(BadRequestException.class);

        verify(postRepository, never()).save(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    void acceptPost_byThreadAuthor_marksAcceptedAndResolvesThread() {
        ForumPost answer = post(700L, otherStudent, "Starvation means waiting forever without a cycle.");
        when(postRepository.findById(700L)).thenReturn(Optional.of(answer));
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(threadAuthor));
        when(postRepository.save(answer)).thenReturn(answer);

        PostResponse response = forumService.acceptPost(700L, "alice@educore.edu");

        assertThat(response.acceptedAnswer()).isTrue();
        assertThat(answer.isAcceptedAnswer()).isTrue();
        assertThat(thread.isResolved()).isTrue();
        verify(threadRepository).save(thread);
    }

    @Test
    void deletePost_byOtherStudent_throwsForbidden() {
        ForumPost reply = post(701L, threadAuthor, "Thanks, that helps.");
        when(postRepository.findById(701L)).thenReturn(Optional.of(reply));
        when(userRepository.findByEmail("bob@educore.edu")).thenReturn(Optional.of(otherStudent));
        when(enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(31L, 100L, EnrollmentStatus.ACTIVE))
                .thenReturn(true);

        assertThatThrownBy(() -> forumService.deletePost(701L, "bob@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(postRepository, never()).delete(any());
        assertThat(thread.getPosts()).contains(reply);
    }

    @Test
    void deletePost_byCourseTeacher_deletesPost() {
        ForumPost reply = post(702L, otherStudent, "Off-topic spam");
        when(postRepository.findById(702L)).thenReturn(Optional.of(reply));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(teacher));

        forumService.deletePost(702L, "ada@educore.edu");

        verify(postRepository).delete(reply);
        assertThat(thread.getPosts()).doesNotContain(reply);
    }

    @Test
    void getCourseThreads_withSearchAndUnresolved_queriesEscapedLowerCasePatternSortedByActivity() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(teacher));
        PageRequest expectedPage = PageRequest.of(1, 5, Sort.by(Sort.Direction.DESC, "lastActivityAt"));
        when(threadRepository.searchByCourse(100L, true, "%dead!_lock 100!%%", expectedPage))
                .thenReturn(new PageImpl<>(List.of(thread), expectedPage, 6));

        Page<ThreadSummaryResponse> result = forumService.getCourseThreads(
                100L, true, "  Dead_Lock 100%  ", PageRequest.of(1, 5), "ada@educore.edu");

        assertThat(result.getContent()).extracting(ThreadSummaryResponse::title)
                .containsExactly("Deadlock vs starvation?");
        assertThat(result.getTotalElements()).isEqualTo(6);
        verify(threadRepository, never()).findByCourseIdAndResolvedFalse(any(), any());
        verify(threadRepository, never()).findByCourseId(any(Long.class), any(Pageable.class));
    }

    @Test
    void getCourseThreads_blankSearch_usesUnresolvedFilterOnly() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(teacher));
        when(threadRepository.findByCourseIdAndResolvedFalse(eq(100L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(thread)));

        Page<ThreadSummaryResponse> result = forumService.getCourseThreads(
                100L, true, "   ", PageRequest.of(0, 20), "ada@educore.edu");

        assertThat(result.getContent()).hasSize(1);
        verify(threadRepository, never()).searchByCourse(any(), anyBoolean(), any(), any());
    }

    @Test
    void getCourseThreads_searchLongerThanLimit_throwsBadRequest() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(userRepository.findByEmail("ada@educore.edu")).thenReturn(Optional.of(teacher));
        String tooLong = "x".repeat(ForumService.MAX_SEARCH_LENGTH + 1);

        assertThatThrownBy(() -> forumService.getCourseThreads(
                100L, false, tooLong, PageRequest.of(0, 20), "ada@educore.edu"))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(threadRepository);
    }

    private ForumPost post(Long id, User author, String body) {
        ForumPost post = ForumPost.builder().thread(thread).author(author).body(body).build();
        post.setId(id);
        thread.getPosts().add(post);
        return post;
    }

    private static User user(Long id, String name, String email, Role role) {
        User user = User.builder()
                .fullName(name)
                .email(email)
                .password("encoded")
                .roles(Set.of(role))
                .build();
        user.setId(id);
        return user;
    }
}
