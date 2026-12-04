package com.educore.lms.material;

import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseModule;
import com.educore.lms.course.CourseModuleRepository;
import com.educore.lms.enrollment.EnrollmentService;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Design Pattern: Proxy (protection proxy) - enforces role, ownership, and enrollment checks and logs material downloads before delegating to RealMaterialService. */
@Slf4j
@Service
@Primary
@RequiredArgsConstructor
public class MaterialAccessProxy implements MaterialService {

    private final RealMaterialService realMaterialService;
    private final UserRepository userRepository;
    private final CourseModuleRepository courseModuleRepository;
    private final MaterialRepository materialRepository;
    private final EnrollmentService enrollmentService;

    @Override
    @Transactional(readOnly = true)
    public List<MaterialResponse> list(Long moduleId, String currentUserEmail) {
        User currentUser = findUserByEmail(currentUserEmail);
        Course course = findModuleById(moduleId).getCourse();
        authorizeRead(course, currentUser);
        return realMaterialService.list(moduleId, currentUserEmail);
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialResponse get(Long materialId, String currentUserEmail) {
        User currentUser = findUserByEmail(currentUserEmail);
        Course course = findMaterialById(materialId).getModule().getCourse();
        authorizeRead(course, currentUser);
        return realMaterialService.get(materialId, currentUserEmail);
    }

    @Override
    @Transactional
    public MaterialResponse upload(
            Long moduleId,
            MultipartFile file,
            String title,
            String description,
            String externalUrl,
            String currentUserEmail
    ) {
        User currentUser = findUserByEmail(currentUserEmail);
        Course course = findModuleById(moduleId).getCourse();
        authorizeWrite(course, currentUser);
        return realMaterialService.upload(moduleId, file, title, description, externalUrl, currentUserEmail);
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialDownload download(Long materialId, String currentUserEmail) {
        User currentUser = findUserByEmail(currentUserEmail);
        Material material = findMaterialById(materialId);
        authorizeRead(material.getModule().getCourse(), currentUser);

        MaterialDownload download = realMaterialService.download(materialId, currentUserEmail);
        log.info("Material download: userEmail={}, userId={}, materialId={}, title={}, timestamp={}",
                currentUser.getEmail(),
                currentUser.getId(),
                material.getId(),
                material.getTitle(),
                Instant.now());
        return download;
    }

    @Override
    @Transactional
    public void delete(Long materialId, String currentUserEmail) {
        User currentUser = findUserByEmail(currentUserEmail);
        Course course = findMaterialById(materialId).getModule().getCourse();
        authorizeWrite(course, currentUser);
        realMaterialService.delete(materialId, currentUserEmail);
    }

    private void authorizeRead(Course course, User user) {
        if (hasRole(user, RoleName.ADMIN)) {
            return;
        }
        if (hasRole(user, RoleName.TEACHER) && isCourseOwner(course, user)) {
            return;
        }
        if (hasRole(user, RoleName.STUDENT) && enrollmentService.isEnrolled(user.getId(), course.getId())) {
            return;
        }
        throw new ForbiddenOperationException("You are not authorized to access materials for this course");
    }

    private void authorizeWrite(Course course, User user) {
        if (hasRole(user, RoleName.ADMIN)) {
            return;
        }
        if (hasRole(user, RoleName.TEACHER) && isCourseOwner(course, user)) {
            return;
        }
        throw new ForbiddenOperationException("You are not authorized to modify materials for this course");
    }

    private boolean hasRole(User user, RoleName roleName) {
        return user.getRoles() != null && user.getRoles().stream()
                .anyMatch(role -> role.getName() == roleName);
    }

    private boolean isCourseOwner(Course course, User user) {
        return course.getTeacher() != null
                && course.getTeacher().getId() != null
                && course.getTeacher().getId().equals(user.getId());
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }

    private CourseModule findModuleById(Long moduleId) {
        return courseModuleRepository.findById(moduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Module not found with id: " + moduleId));
    }

    private Material findMaterialById(Long materialId) {
        return materialRepository.findById(materialId)
                .orElseThrow(() -> new ResourceNotFoundException("Material not found with id: " + materialId));
    }
}
