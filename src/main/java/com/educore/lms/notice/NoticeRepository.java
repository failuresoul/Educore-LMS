package com.educore.lms.notice;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NoticeRepository extends JpaRepository<Notice, Long> {

    @Query("""
            SELECT n FROM Notice n
            WHERE n.course IS NULL
              AND (n.expiresAt IS NULL OR n.expiresAt > :now)
            ORDER BY n.pinned DESC, n.publishedAt DESC
            """)
    List<Notice> findActiveGlobalNotices(@Param("now") Instant now);

    @Query("""
            SELECT n FROM Notice n
            WHERE (n.course IS NULL OR n.course.id IN :courseIds)
              AND (n.expiresAt IS NULL OR n.expiresAt > :now)
            ORDER BY n.pinned DESC, n.publishedAt DESC
            """)
    List<Notice> findActiveGlobalAndCourseNotices(
            @Param("courseIds") Collection<Long> courseIds,
            @Param("now") Instant now
    );

    @Query("""
            SELECT n FROM Notice n
            WHERE n.expiresAt IS NULL OR n.expiresAt > :now
            ORDER BY n.pinned DESC, n.publishedAt DESC
            """)
    List<Notice> findAllActiveNotices(@Param("now") Instant now);

    @Query("""
            SELECT n FROM Notice n
            WHERE n.course.id = :courseId
              AND (n.expiresAt IS NULL OR n.expiresAt > :now)
            ORDER BY n.pinned DESC, n.publishedAt DESC
            """)
    List<Notice> findActiveByCourseId(@Param("courseId") Long courseId, @Param("now") Instant now);

    @Query("""
            SELECT n FROM Notice n
            WHERE n.expiresAt IS NOT NULL
              AND n.expiresAt <= :now
            ORDER BY n.publishedAt DESC
            """)
    List<Notice> findAllExpiredNotices(@Param("now") Instant now);

    @Query("""
            SELECT n FROM Notice n
            WHERE n.course.id IN :courseIds
              AND n.expiresAt IS NOT NULL
              AND n.expiresAt <= :now
            ORDER BY n.publishedAt DESC
            """)
    List<Notice> findExpiredByCourseIds(
            @Param("courseIds") Collection<Long> courseIds,
            @Param("now") Instant now
    );

    List<Notice> findByCourseId(Long courseId);

    List<Notice> findByAuthorId(Long authorId);
}
