package com.educore.lms.notice;

import com.educore.lms.course.Course;
import com.educore.lms.user.User;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class NoticeMapper {

    public Notice toEntity(NoticeRequest request, Course course, User author) {
        return Notice.builder()
                .title(request.title().trim())
                .content(request.content().trim())
                .course(course)
                .author(author)
                .pinned(Boolean.TRUE.equals(request.pinned()))
                .priority(request.priority() != null ? request.priority() : NoticePriority.NORMAL)
                .publishedAt(Instant.now())
                .expiresAt(request.expiresAt())
                .build();
    }

    public void updateEntity(Notice notice, NoticeRequest request) {
        notice.setTitle(request.title().trim());
        notice.setContent(request.content().trim());
        if (request.priority() != null) {
            notice.setPriority(request.priority());
        }
        if (request.pinned() != null) {
            notice.setPinned(request.pinned());
        }
        notice.setExpiresAt(request.expiresAt());
    }

    public NoticeResponse toResponse(Notice notice) {
        return new NoticeResponse(
                notice.getId(),
                notice.getTitle(),
                notice.getContent(),
                notice.getCourse() != null ? notice.getCourse().getId() : null,
                notice.getCourse() != null ? notice.getCourse().getTitle() : null,
                notice.getAuthor() != null ? notice.getAuthor().getId() : null,
                notice.getAuthor() != null ? notice.getAuthor().getFullName() : null,
                notice.isPinned(),
                notice.getPriority(),
                notice.getPublishedAt(),
                notice.getExpiresAt(),
                notice.getCreatedAt(),
                notice.getUpdatedAt()
        );
    }
}
