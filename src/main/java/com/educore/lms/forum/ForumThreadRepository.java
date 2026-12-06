package com.educore.lms.forum;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ForumThreadRepository extends JpaRepository<ForumThread, Long> {

    Page<ForumThread> findByCourseId(Long courseId, Pageable pageable);

    Page<ForumThread> findByCourseIdAndResolvedFalse(Long courseId, Pageable pageable);

    /**
     * Threads in a course whose title or body contains {@code pattern}, case-insensitively.
     * {@code pattern} must be a lower-case LIKE pattern that uses {@code !} as its escape character.
     */
    @Query("""
            select t from ForumThread t
            where t.course.id = :courseId
              and (:unresolvedOnly = false or t.resolved = false)
              and (lower(t.title) like :pattern escape '!' or lower(t.body) like :pattern escape '!')
            """)
    Page<ForumThread> searchByCourse(
            @Param("courseId") Long courseId,
            @Param("unresolvedOnly") boolean unresolvedOnly,
            @Param("pattern") String pattern,
            Pageable pageable
    );

    java.util.List<ForumThread> findByCourseId(Long courseId);

    java.util.List<ForumThread> findByAuthorId(Long authorId);
}
