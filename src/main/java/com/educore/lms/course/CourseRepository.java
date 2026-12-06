package com.educore.lms.course;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseRepository extends JpaRepository<Course, Long> {

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    Optional<Course> findByCodeIgnoreCase(String code);

    Page<Course> findByPublishedTrue(Pageable pageable);

    @Query("SELECT c FROM Course c WHERE c.published = true AND "
            + "(:search IS NULL OR :search = '' OR "
            + "LOWER(c.title) LIKE LOWER(CONCAT('%', :search, '%')) OR "
            + "LOWER(c.code) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<Course> searchPublishedCourses(@Param("search") String search, Pageable pageable);

    List<Course> findByTeacherIdOrderByCreatedAtDesc(Long teacherId);

    List<Course> findAllByOrderByCreatedAtDesc();

    @Query("SELECT DISTINCT c FROM Course c "
            + "JOIN com.educore.lms.enrollment.Enrollment e ON e.course.id = c.id "
            + "WHERE e.student.id = :studentId AND e.status = com.educore.lms.enrollment.EnrollmentStatus.ACTIVE "
            + "ORDER BY c.createdAt DESC")
    List<Course> findEnrolledCoursesByStudentId(@Param("studentId") Long studentId);

    List<Course> findByTeacherId(Long teacherId);
}
