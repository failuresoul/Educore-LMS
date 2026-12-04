package com.educore.lms.forum;

import com.educore.lms.course.Course;
import com.educore.lms.user.User;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class ForumMapper {

    public ForumThread toEntity(ThreadRequest request, Course course, User author, Instant now) {
        return ForumThread.builder()
                .course(course)
                .author(author)
                .title(request.title().trim())
                .body(request.body().trim())
                .type(request.type() != null ? request.type() : ThreadType.DISCUSSION)
                .lastActivityAt(now)
                .build();
    }

    public void updateEntity(ForumThread thread, ThreadRequest request) {
        thread.setTitle(request.title().trim());
        thread.setBody(request.body().trim());
        if (request.type() != null) {
            thread.setType(request.type());
        }
    }

    public ForumPost toEntity(PostRequest request, ForumThread thread, User author) {
        return ForumPost.builder()
                .thread(thread)
                .author(author)
                .body(request.body().trim())
                .build();
    }

    public ThreadSummaryResponse toSummary(ForumThread thread) {
        return new ThreadSummaryResponse(
                thread.getId(),
                thread.getCourse().getId(),
                thread.getAuthor().getId(),
                thread.getAuthor().getFullName(),
                thread.getTitle(),
                thread.getType(),
                thread.isResolved(),
                thread.isLocked(),
                thread.getPosts().size(),
                thread.getCreatedAt(),
                thread.getLastActivityAt()
        );
    }

    public ThreadDetailResponse toDetail(ForumThread thread) {
        return new ThreadDetailResponse(
                thread.getId(),
                thread.getCourse().getId(),
                thread.getCourse().getTitle(),
                thread.getAuthor().getId(),
                thread.getAuthor().getFullName(),
                thread.getTitle(),
                thread.getBody(),
                thread.getType(),
                thread.isResolved(),
                thread.isLocked(),
                thread.getCreatedAt(),
                thread.getUpdatedAt(),
                thread.getLastActivityAt(),
                thread.getPosts().stream().map(this::toResponse).toList()
        );
    }

    public PostResponse toResponse(ForumPost post) {
        return new PostResponse(
                post.getId(),
                post.getThread().getId(),
                post.getAuthor().getId(),
                post.getAuthor().getFullName(),
                post.getBody(),
                post.isAcceptedAnswer(),
                post.getCreatedAt(),
                post.getEditedAt()
        );
    }
}
