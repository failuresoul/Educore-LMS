package com.educore.lms.enrollment;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseRepository;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Design Pattern: Singleton - Spring-managed singleton service component
 */
@Service
@RequiredArgsConstructor
public class EnrollmentService {

    private final EnrollmentRepository enrollmentRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final EnrollmentMapper enrollmentMapper;

    public boolean isEnrolled(Long studentId, Long courseId) {
        if (studentId == null || courseId == null) {
            return false;
        }
        return enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(studentId, courseId, EnrollmentStatus.ACTIVE);
    }

    @Transactional
    public EnrollmentResponse enrollStudent(Long courseId, String studentEmail) {
        User student = getUserByEmail(studentEmail);
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));

        if (!course.isPublished()) {
            throw new BadRequestException("Cannot enroll in an unpublished course");
        }

        Optional<Enrollment> existingOpt = enrollmentRepository.findByStudentIdAndCourseId(student.getId(), courseId);
        if (existingOpt.isPresent()) {
            Enrollment existing = existingOpt.get();
            if (existing.getStatus() == EnrollmentStatus.ACTIVE) {
                throw new ConflictException("Student is already enrolled in course: " + course.getCode());
            }

            existing.setStatus(EnrollmentStatus.ACTIVE);
            existing.setEnrolledAt(Instant.now());
            Enrollment saved = enrollmentRepository.save(existing);
            return enrollmentMapper.toResponse(saved);
        }

        Enrollment enrollment = Enrollment.builder()
                .student(student)
                .course(course)
                .enrolledAt(Instant.now())
                .status(EnrollmentStatus.ACTIVE)
                .build();

        Enrollment saved = enrollmentRepository.save(enrollment);
        return enrollmentMapper.toResponse(saved);
    }

    @Transactional
    public void dropCourse(Long courseId, String studentEmail) {
        User student = getUserByEmail(studentEmail);
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));

        Enrollment enrollment = enrollmentRepository.findByStudentIdAndCourseId(student.getId(), courseId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Enrollment not found for student in course: " + course.getCode()));

        enrollment.setStatus(EnrollmentStatus.DROPPED);
        enrollmentRepository.save(enrollment);
    }

    @Transactional(readOnly = true)
    public List<EnrollmentResponse> getCourseStudents(Long courseId, String currentUserEmail) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
        User currentUser = getUserByEmail(currentUserEmail);

        boolean isAdmin = currentUser.getRoles() != null && currentUser.getRoles().stream()
                .anyMatch(role -> role.getName() == RoleName.ADMIN);
        boolean isOwner = course.getTeacher() != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(currentUser.getId());

        if (!isAdmin && !isOwner) {
            throw new ForbiddenOperationException("You are not authorized to view students of this course");
        }

        List<Enrollment> enrollments = enrollmentRepository.findByCourseIdWithStudent(courseId);
        return enrollments.stream()
                .map(enrollmentMapper::toResponse)
                .toList();
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }
}
