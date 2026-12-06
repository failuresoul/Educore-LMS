package com.educore.lms.course;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ConflictException;
import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Design Pattern: Singleton - Spring-managed singleton service component
 */
@Service
@RequiredArgsConstructor
public class CourseService {

    private final CourseRepository courseRepository;
    private final CourseModuleRepository courseModuleRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final CourseMapper courseMapper;
    private final CourseContentCleaner courseContentCleaner;

    @Transactional(readOnly = true)
    public Page<CourseResponse> getPublishedCourses(String search, Pageable pageable) {
        Page<Course> courses;
        if (search != null && !search.trim().isEmpty()) {
            courses = courseRepository.searchPublishedCourses(search.trim(), pageable);
        } else {
            courses = courseRepository.findByPublishedTrue(pageable);
        }

        return courses.map(this::toCourseResponseWithCounts);
    }

    @Transactional(readOnly = true)
    public CourseResponse getCourseById(Long id, String currentUserEmail) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + id));

        if (!course.isPublished()) {
            User currentUser = getUserByEmail(currentUserEmail);
            if (!isAdmin(currentUser) && !isTeacherOwner(course, currentUser)) {
                throw new ForbiddenOperationException("Course is not published");
            }
        }

        return toCourseResponseWithCounts(course);
    }

    @Transactional(readOnly = true)
    public List<CourseResponse> getMyCourses(String currentUserEmail) {
        User user = getUserByEmail(currentUserEmail);

        boolean isTeacher = hasRole(user, RoleName.TEACHER);
        boolean isStudent = hasRole(user, RoleName.STUDENT);

        List<Course> courses;
        if (isAdmin(user)) {
            // Admins oversee the whole platform, including teachers' unpublished drafts
            courses = courseRepository.findAllByOrderByCreatedAtDesc();
        } else if (isTeacher) {
            courses = courseRepository.findByTeacherIdOrderByCreatedAtDesc(user.getId());
        } else if (isStudent) {
            courses = courseRepository.findEnrolledCoursesByStudentId(user.getId());
        } else {
            courses = courseRepository.findByTeacherIdOrderByCreatedAtDesc(user.getId());
        }

        return courses.stream()
                .map(this::toCourseResponseWithCounts)
                .toList();
    }

    @Transactional
    public CourseResponse createCourse(CourseRequest request, String currentUserEmail) {
        User teacher = getUserByEmail(currentUserEmail);

        String normalizedCode = request.code().trim().toUpperCase();
        if (courseRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ConflictException("Course with code " + normalizedCode + " already exists");
        }

        Course course = courseMapper.toCourseEntity(request, teacher);
        Course saved = courseRepository.save(course);
        return courseMapper.toCourseResponse(saved, 0, 0);
    }

    @Transactional
    public CourseResponse updateCourse(Long id, CourseRequest request, String currentUserEmail) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + id));

        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(course, currentUser, "update");

        String normalizedCode = request.code().trim().toUpperCase();
        if (courseRepository.existsByCodeIgnoreCaseAndIdNot(normalizedCode, id)) {
            throw new ConflictException("Course with code " + normalizedCode + " already exists");
        }

        courseMapper.updateCourseFromRequest(course, request);
        Course updated = courseRepository.save(course);
        return toCourseResponseWithCounts(updated);
    }

    @Transactional
    public void deleteCourse(Long id, String currentUserEmail) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + id));

        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(course, currentUser, "delete");

        courseContentCleaner.deleteCourse(course);
    }

    @Transactional
    public CourseResponse publishCourse(Long id, Boolean published, String currentUserEmail) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + id));

        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(course, currentUser, "publish");

        boolean targetState = published != null ? published : true;
        course.setPublished(targetState);
        Course saved = courseRepository.save(course);
        return toCourseResponseWithCounts(saved);
    }

    @Transactional(readOnly = true)
    public List<ModuleResponse> getModules(Long courseId, String currentUserEmail) {
        verifyCourseAccess(courseId, currentUserEmail);
        return courseModuleRepository.findByCourseIdOrderByPositionAsc(courseId).stream()
                .map(courseMapper::toModuleResponse)
                .toList();
    }

    @Transactional
    public ModuleResponse createModule(Long courseId, ModuleRequest request, String currentUserEmail) {
        Course course = verifyCourseAccess(courseId, currentUserEmail);

        int nextPosition = request.position() != null
                ? request.position()
                : courseModuleRepository.countByCourseId(courseId) + 1;

        CourseModule module = courseMapper.toModuleEntity(request, course, nextPosition);
        course.addModule(module);
        CourseModule saved = courseModuleRepository.save(module);
        return courseMapper.toModuleResponse(saved);
    }

    @Transactional
    public ModuleResponse updateModule(Long courseId, Long moduleId, ModuleRequest request, String currentUserEmail) {
        verifyCourseAccess(courseId, currentUserEmail);

        CourseModule module = courseModuleRepository.findByIdAndCourseId(moduleId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Module not found with id: " + moduleId + " in course: " + courseId));

        courseMapper.updateModuleFromRequest(module, request);
        CourseModule saved = courseModuleRepository.save(module);
        return courseMapper.toModuleResponse(saved);
    }

    @Transactional
    public void deleteModule(Long courseId, Long moduleId, String currentUserEmail) {
        Course course = verifyCourseAccess(courseId, currentUserEmail);

        CourseModule module = courseModuleRepository.findByIdAndCourseId(moduleId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Module not found with id: " + moduleId + " in course: " + courseId));

        course.removeModule(module);
        courseModuleRepository.delete(module);
    }

    @Transactional
    public List<ModuleResponse> reorderModules(Long courseId, List<Long> moduleIds, String currentUserEmail) {
        verifyCourseAccess(courseId, currentUserEmail);

        if (moduleIds == null || moduleIds.isEmpty()) {
            throw new BadRequestException("Module IDs list cannot be empty");
        }

        List<CourseModule> modules = courseModuleRepository.findByCourseIdOrderByPositionAsc(courseId);
        if (modules.size() != moduleIds.size()) {
            throw new BadRequestException("Reorder module IDs count does not match course modules count");
        }

        List<CourseModule> updatedModules = new ArrayList<>();
        for (int i = 0; i < moduleIds.size(); i++) {
            Long targetId = moduleIds.get(i);
            CourseModule targetModule = modules.stream()
                    .filter(m -> m.getId().equals(targetId))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException(
                            "Module with id " + targetId + " does not belong to course " + courseId));
            targetModule.setPosition(i + 1);
            updatedModules.add(targetModule);
        }

        List<CourseModule> saved = courseModuleRepository.saveAll(updatedModules);
        return saved.stream()
                .map(courseMapper::toModuleResponse)
                .toList();
    }

    private Course verifyCourseAccess(Long courseId, String currentUserEmail) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
        User currentUser = getUserByEmail(currentUserEmail);
        verifyCourseOwnerOrAdmin(course, currentUser, "manage modules of");
        return course;
    }

    private void verifyCourseOwnerOrAdmin(Course course, User currentUser, String action) {
        if (!isAdmin(currentUser) && !isTeacherOwner(course, currentUser)) {
            throw new ForbiddenOperationException("You are not authorized to " + action + " this course");
        }
    }

    private boolean isTeacherOwner(Course course, User user) {
        return course.getTeacher() != null
                && user != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(user.getId());
    }

    private boolean isAdmin(User user) {
        return hasRole(user, RoleName.ADMIN);
    }

    private boolean hasRole(User user, RoleName roleName) {
        if (user == null || user.getRoles() == null) {
            return false;
        }
        return user.getRoles().stream()
                .anyMatch(role -> role.getName() == roleName);
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }

    private CourseResponse toCourseResponseWithCounts(Course course) {
        int moduleCount = courseModuleRepository.countByCourseId(course.getId());
        long enrolledCount = enrollmentRepository.countByCourseIdAndStatus(course.getId(), EnrollmentStatus.ACTIVE);
        return courseMapper.toCourseResponse(course, moduleCount, enrolledCount);
    }
}
