package com.educore.lms.course;

import com.educore.lms.user.User;
import org.springframework.stereotype.Component;

@Component
public class CourseMapper {

    public CourseResponse toCourseResponse(Course course, int moduleCount, long enrolledCount) {
        Long teacherId = course.getTeacher() != null ? course.getTeacher().getId() : null;
        String teacherName = course.getTeacher() != null ? course.getTeacher().getFullName() : null;

        return new CourseResponse(
                course.getId(),
                course.getCode(),
                course.getTitle(),
                course.getDescription(),
                course.getCredit(),
                course.isPublished(),
                teacherId,
                teacherName,
                moduleCount,
                enrolledCount,
                course.getCreatedAt(),
                course.getUpdatedAt()
        );
    }

    public Course toCourseEntity(CourseRequest request, User teacher) {
        return Course.builder()
                .code(request.code() != null ? request.code().trim().toUpperCase() : null)
                .title(request.title() != null ? request.title().trim() : null)
                .description(request.description() != null ? request.description().trim() : null)
                .credit(request.credit() != null ? request.credit() : 0.0)
                .published(Boolean.TRUE.equals(request.published()))
                .teacher(teacher)
                .build();
    }

    public void updateCourseFromRequest(Course course, CourseRequest request) {
        if (request.code() != null) {
            course.setCode(request.code().trim().toUpperCase());
        }
        if (request.title() != null) {
            course.setTitle(request.title().trim());
        }
        if (request.description() != null) {
            course.setDescription(request.description().trim());
        }
        if (request.credit() != null) {
            course.setCredit(request.credit());
        }
        if (request.published() != null) {
            course.setPublished(request.published());
        }
    }

    public ModuleResponse toModuleResponse(CourseModule module) {
        Long courseId = module.getCourse() != null ? module.getCourse().getId() : null;
        return new ModuleResponse(
                module.getId(),
                courseId,
                module.getTitle(),
                module.getDescription(),
                module.getPosition(),
                module.getCreatedAt(),
                module.getUpdatedAt()
        );
    }

    public CourseModule toModuleEntity(ModuleRequest request, Course course, int position) {
        return CourseModule.builder()
                .title(request.title() != null ? request.title().trim() : null)
                .description(request.description() != null ? request.description().trim() : null)
                .position(request.position() != null ? request.position() : position)
                .course(course)
                .build();
    }

    public void updateModuleFromRequest(CourseModule module, ModuleRequest request) {
        if (request.title() != null) {
            module.setTitle(request.title().trim());
        }
        if (request.description() != null) {
            module.setDescription(request.description().trim());
        }
        if (request.position() != null) {
            module.setPosition(request.position());
        }
    }
}
