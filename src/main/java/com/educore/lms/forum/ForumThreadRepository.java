package com.educore.lms.forum;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ForumThreadRepository extends JpaRepository<ForumThread, Long> {

    Page<ForumThread> findByCourseId(Long courseId, Pageable pageable);

    Page<ForumThread> findByCourseIdAndResolvedFalse(Long courseId, Pageable pageable);

    java.util.List<ForumThread> findByCourseId(Long courseId);

    java.util.List<ForumThread> findByAuthorId(Long authorId);
}
