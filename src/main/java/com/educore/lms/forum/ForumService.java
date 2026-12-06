package com.educore.lms.forum;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.notification.ChannelType;
import com.educore.lms.notification.ForumReplyNotification;
import com.educore.lms.notification.NotificationService;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Design Pattern: Singleton - Spring-managed singleton service for course discussion forums.
 */
@Service
@RequiredArgsConstructor
public class ForumService {

    static final int MAX_SEARCH_LENGTH = 100;

    private final ForumThreadRepository threadRepository;
    private final ForumPostRepository postRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final ForumMapper forumMapper;

    @Transactional(readOnly = true)
    public Page<ThreadSummaryResponse> getCourseThreads(
            Long courseId,
            boolean unresolvedOnly,
            String search,
            Pageable pageable,
            String currentUserEmail
    ) {
        Course course = findCourseById(courseId);
        User user = findUserByEmail(currentUserEmail);
        verifyForumAccess(course, user);

        Pageable byActivity = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "lastActivityAt")
        );
        String term = search == null ? "" : search.strip();
        if (term.length() > MAX_SEARCH_LENGTH) {
            throw new BadRequestException("Search text must be at most " + MAX_SEARCH_LENGTH + " characters");
        }

        Page<ForumThread> threads;
        if (!term.isEmpty()) {
            threads = threadRepository.searchByCourse(courseId, unresolvedOnly, toLikePattern(term), byActivity);
        } else if (unresolvedOnly) {
            threads = threadRepository.findByCourseIdAndResolvedFalse(courseId, byActivity);
        } else {
            threads = threadRepository.findByCourseId(courseId, byActivity);
        }
        return threads.map(forumMapper::toSummary);
    }

    @Transactional
    public ThreadDetailResponse createThread(Long courseId, ThreadRequest request, String currentUserEmail) {
        Course course = findCourseById(courseId);
        User author = findUserByEmail(currentUserEmail);
        verifyForumAccess(course, author);
        validateThreadRequest(request);

        ForumThread saved = threadRepository.save(forumMapper.toEntity(request, course, author, Instant.now()));
        return forumMapper.toDetail(saved);
    }

    @Transactional(readOnly = true)
    public ThreadDetailResponse getThread(Long threadId, String currentUserEmail) {
        ForumThread thread = findThreadById(threadId);
        User user = findUserByEmail(currentUserEmail);
        verifyForumAccess(thread.getCourse(), user);
        return forumMapper.toDetail(thread);
    }

    @Transactional
    public ThreadDetailResponse updateThread(Long threadId, ThreadRequest request, String currentUserEmail) {
        ForumThread thread = findThreadById(threadId);
        User user = findUserByEmail(currentUserEmail);
        verifyForumAccess(thread.getCourse(), user);
        if (!isSameUser(thread.getAuthor(), user) && !isModerator(thread.getCourse(), user)) {
            throw new ForbiddenOperationException("You are not authorized to update this thread");
        }
        validateThreadRequest(request);
        if (request.type() == ThreadType.DISCUSSION && thread.getType() == ThreadType.QUESTION) {
            clearAcceptedAnswer(thread);
        }

        forumMapper.updateEntity(thread, request);
        return forumMapper.toDetail(threadRepository.save(thread));
    }

    @Transactional
    public void deleteThread(Long threadId, String currentUserEmail) {
        ForumThread thread = findThreadById(threadId);
        User user = findUserByEmail(currentUserEmail);
        verifyForumAccess(thread.getCourse(), user);
        if (!isSameUser(thread.getAuthor(), user) && !isModerator(thread.getCourse(), user)) {
            throw new ForbiddenOperationException("You are not authorized to delete this thread");
        }
        threadRepository.delete(thread);
    }

    @Transactional
    public PostResponse addPost(Long threadId, PostRequest request, String currentUserEmail) {
        ForumThread thread = findThreadById(threadId);
        User author = findUserByEmail(currentUserEmail);
        verifyForumAccess(thread.getCourse(), author);
        if (thread.isLocked()) {
            throw new BadRequestException("This thread is locked and does not accept new replies");
        }
        validatePostRequest(request);

        ForumPost post = postRepository.save(forumMapper.toEntity(request, thread, author));
        thread.getPosts().add(post);
        thread.setLastActivityAt(Instant.now());
        threadRepository.save(thread);

        notifyThreadAuthor(thread, author);
        return forumMapper.toResponse(post);
    }

    @Transactional
    public PostResponse updatePost(Long postId, PostRequest request, String currentUserEmail) {
        ForumPost post = findPostById(postId);
        User user = findUserByEmail(currentUserEmail);
        Course course = post.getThread().getCourse();
        verifyForumAccess(course, user);
        if (!isSameUser(post.getAuthor(), user) && !isModerator(course, user)) {
            throw new ForbiddenOperationException("You are not authorized to update this post");
        }
        validatePostRequest(request);

        post.setBody(request.body().trim());
        post.setEditedAt(Instant.now());
        return forumMapper.toResponse(postRepository.save(post));
    }

    @Transactional
    public void deletePost(Long postId, String currentUserEmail) {
        ForumPost post = findPostById(postId);
        User user = findUserByEmail(currentUserEmail);
        ForumThread thread = post.getThread();
        verifyForumAccess(thread.getCourse(), user);
        if (!isSameUser(post.getAuthor(), user) && !isModerator(thread.getCourse(), user)) {
            throw new ForbiddenOperationException("You are not authorized to delete this post");
        }

        if (post.isAcceptedAnswer()) {
            thread.setResolved(false);
        }
        thread.getPosts().remove(post);
        postRepository.delete(post);
    }

    @Transactional
    public PostResponse acceptPost(Long postId, String currentUserEmail) {
        ForumPost post = findPostById(postId);
        User user = findUserByEmail(currentUserEmail);
        ForumThread thread = post.getThread();
        if (!isSameUser(thread.getAuthor(), user) && !isTeacherOwner(thread.getCourse(), user)) {
            throw new ForbiddenOperationException(
                    "Only the thread author or the course teacher can accept an answer");
        }
        if (thread.getType() != ThreadType.QUESTION) {
            throw new BadRequestException("Only QUESTION threads can have an accepted answer");
        }

        for (ForumPost other : thread.getPosts()) {
            if (other != post && other.isAcceptedAnswer()) {
                other.setAcceptedAnswer(false);
            }
        }
        post.setAcceptedAnswer(true);
        thread.setResolved(true);
        threadRepository.save(thread);
        return forumMapper.toResponse(postRepository.save(post));
    }

    @Transactional
    public ThreadDetailResponse lockThread(Long threadId, Boolean locked, String currentUserEmail) {
        ForumThread thread = findThreadById(threadId);
        User user = findUserByEmail(currentUserEmail);
        if (!isModerator(thread.getCourse(), user)) {
            throw new ForbiddenOperationException("Only the course teacher or an administrator can lock threads");
        }

        thread.setLocked(locked != null ? locked : !thread.isLocked());
        return forumMapper.toDetail(threadRepository.save(thread));
    }

    private void notifyThreadAuthor(ForumThread thread, User replier) {
        User threadAuthor = thread.getAuthor();
        if (threadAuthor == null || isSameUser(threadAuthor, replier)) {
            return;
        }
        notificationService.notifyUsers(
                List.of(threadAuthor),
                channel -> new ForumReplyNotification(
                        channel, thread.getId(), thread.getTitle(), replier.getFullName()),
                Set.of(ChannelType.IN_APP)
        );
    }

    private void clearAcceptedAnswer(ForumThread thread) {
        thread.getPosts().forEach(p -> p.setAcceptedAnswer(false));
        thread.setResolved(false);
    }

    /**
     * Lower-cases the term and escapes LIKE wildcards with {@code !} (the escape character used by
     * {@link ForumThreadRepository#searchByCourse}), so "%" and "_" in user input match literally.
     */
    static String toLikePattern(String term) {
        String escaped = term.toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    private void verifyForumAccess(Course course, User user) {
        if (isAdmin(user) || isTeacherOwner(course, user)) {
            return;
        }
        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(
                user.getId(), course.getId(), EnrollmentStatus.ACTIVE);
        if (!enrolled) {
            throw new ForbiddenOperationException("You do not have access to this course forum");
        }
    }

    private void validateThreadRequest(ThreadRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new BadRequestException("Thread title is required");
        }
        if (request.body() == null || request.body().isBlank()) {
            throw new BadRequestException("Thread body is required");
        }
    }

    private void validatePostRequest(PostRequest request) {
        if (request == null || request.body() == null || request.body().isBlank()) {
            throw new BadRequestException("Post body is required");
        }
    }

    private boolean isModerator(Course course, User user) {
        return isAdmin(user) || isTeacherOwner(course, user);
    }

    private boolean isTeacherOwner(Course course, User user) {
        return course != null && isSameUser(course.getTeacher(), user);
    }

    private boolean isSameUser(User a, User b) {
        return a != null && b != null && a.getId() != null && Objects.equals(a.getId(), b.getId());
    }

    private boolean isAdmin(User user) {
        return user != null
                && user.getRoles() != null
                && user.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN);
    }

    private ForumThread findThreadById(Long id) {
        return threadRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Thread not found with id: " + id));
    }

    private ForumPost findPostById(Long id) {
        return postRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Post not found with id: " + id));
    }

    private Course findCourseById(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + id));
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }
}
