package com.educore.lms.material;

import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.course.Course;
import com.educore.lms.course.CourseModule;
import com.educore.lms.course.CourseModuleRepository;
import com.educore.lms.enrollment.EnrollmentService;
import com.educore.lms.user.Role;
import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaterialAccessProxyTest {

    @Mock
    private RealMaterialService realMaterialService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CourseModuleRepository courseModuleRepository;

    @Mock
    private MaterialRepository materialRepository;

    @Mock
    private EnrollmentService enrollmentService;

    @InjectMocks
    private MaterialAccessProxy proxy;

    private Course course;
    private CourseModule module;
    private Material material;
    private User ownerTeacher;
    private User otherTeacher;
    private User student;
    private User admin;

    @BeforeEach
    void setUp() {
        ownerTeacher = userWithRole(1L, "owner@educore.local", RoleName.TEACHER);
        otherTeacher = userWithRole(2L, "other@educore.local", RoleName.TEACHER);
        student = userWithRole(3L, "student@educore.local", RoleName.STUDENT);
        admin = userWithRole(4L, "admin@educore.local", RoleName.ADMIN);

        course = Course.builder().code("CS101").title("Intro CS").teacher(ownerTeacher).build();
        course.setId(10L);

        module = CourseModule.builder().title("Week 1").position(1).course(course).build();
        module.setId(20L);

        material = Material.builder().title("Syllabus").module(module).uploadedBy(ownerTeacher).build();
        material.setId(30L);
    }

    @Test
    void get_studentNotEnrolled_throwsForbiddenAndNeverCallsRealService() {
        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(materialRepository.findById(material.getId())).thenReturn(Optional.of(material));
        when(enrollmentService.isEnrolled(student.getId(), course.getId())).thenReturn(false);

        assertThatThrownBy(() -> proxy.get(material.getId(), student.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);

        verifyNoInteractions(realMaterialService);
    }

    @Test
    void listAndDownload_studentEnrolled_delegatesToRealService() {
        MaterialResponse response = new MaterialResponse(
                30L, 20L, "Syllabus", null, MaterialType.FILE, "syllabus.pdf",
                "application/pdf", 100L, "/uploads/key", null, 1L, "Owner", null
        );
        MaterialDownload download = new MaterialDownload(
                new ByteArrayResource(new byte[]{1, 2}), "syllabus.pdf", "application/pdf"
        );

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(courseModuleRepository.findById(module.getId())).thenReturn(Optional.of(module));
        when(materialRepository.findById(material.getId())).thenReturn(Optional.of(material));
        when(enrollmentService.isEnrolled(student.getId(), course.getId())).thenReturn(true);
        when(realMaterialService.list(module.getId(), student.getEmail())).thenReturn(List.of(response));
        when(realMaterialService.download(material.getId(), student.getEmail())).thenReturn(download);

        List<MaterialResponse> listResult = proxy.list(module.getId(), student.getEmail());
        MaterialDownload downloadResult = proxy.download(material.getId(), student.getEmail());

        assertThat(listResult).containsExactly(response);
        assertThat(downloadResult).isEqualTo(download);
        verify(realMaterialService).list(module.getId(), student.getEmail());
        verify(realMaterialService).download(material.getId(), student.getEmail());
    }

    @Test
    void uploadAndDelete_otherTeacher_throwsForbiddenAndNeverCallsRealService() {
        MockMultipartFile file = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});

        when(userRepository.findByEmail(otherTeacher.getEmail())).thenReturn(Optional.of(otherTeacher));
        when(courseModuleRepository.findById(module.getId())).thenReturn(Optional.of(module));
        when(materialRepository.findById(material.getId())).thenReturn(Optional.of(material));

        assertThatThrownBy(() -> proxy.upload(module.getId(), file, "Notes", null, null, otherTeacher.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> proxy.delete(material.getId(), otherTeacher.getEmail()))
                .isInstanceOf(ForbiddenOperationException.class);

        verifyNoInteractions(realMaterialService);
    }

    @Test
    void uploadAndDelete_admin_delegatesToRealService() {
        MockMultipartFile file = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});
        MaterialResponse expected = new MaterialResponse(
                31L, 20L, "Admin Notes", null, MaterialType.FILE, "notes.pdf",
                "application/pdf", 1L, "/uploads/key", null, 4L, "Admin", null
        );

        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(courseModuleRepository.findById(module.getId())).thenReturn(Optional.of(module));
        when(materialRepository.findById(material.getId())).thenReturn(Optional.of(material));
        when(realMaterialService.upload(module.getId(), file, "Admin Notes", null, null, admin.getEmail()))
                .thenReturn(expected);

        MaterialResponse actual = proxy.upload(module.getId(), file, "Admin Notes", null, null, admin.getEmail());
        proxy.delete(material.getId(), admin.getEmail());

        assertThat(actual).isEqualTo(expected);
        verify(realMaterialService).upload(module.getId(), file, "Admin Notes", null, null, admin.getEmail());
        verify(realMaterialService).delete(material.getId(), admin.getEmail());
    }

    private User userWithRole(Long id, String email, RoleName roleName) {
        User user = User.builder()
                .fullName(roleName.name() + " User")
                .email(email)
                .password("encoded")
                .roles(Set.of(Role.builder().name(roleName).build()))
                .build();
        user.setId(id);
        return user;
    }
}
