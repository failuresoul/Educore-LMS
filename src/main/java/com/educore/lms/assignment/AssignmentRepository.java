package com.educore.lms.assignment;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    List<Assignment> findByCourseIdOrderByDueAtAsc(Long courseId);

    List<Assignment> findByCourseIdAndPublishedTrueOrderByDueAtAsc(Long courseId);

    List<Assignment> findByCourseIdInAndPublishedTrueAndDueAtBetweenOrderByDueAtAsc(
            Collection<Long> courseIds,
            Instant start,
            Instant end
    );
}
