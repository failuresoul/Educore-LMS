package com.educore.lms.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.user.RoleName;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DashboardFactoryTest {

    @Mock
    private DashboardBuilder adminBuilder;

    @Mock
    private DashboardBuilder teacherBuilder;

    @Mock
    private DashboardBuilder studentBuilder;

    @Test
    void getBuilder_forEachRole_returnsMatchingBuilder() {
        when(adminBuilder.supports()).thenReturn(RoleName.ADMIN);
        when(teacherBuilder.supports()).thenReturn(RoleName.TEACHER);
        when(studentBuilder.supports()).thenReturn(RoleName.STUDENT);

        DashboardFactory factory = new DashboardFactory(List.of(adminBuilder, teacherBuilder, studentBuilder));

        assertThat(factory.getBuilder(RoleName.ADMIN)).isSameAs(adminBuilder);
        assertThat(factory.getBuilder(RoleName.TEACHER)).isSameAs(teacherBuilder);
        assertThat(factory.getBuilder(RoleName.STUDENT)).isSameAs(studentBuilder);
    }

    @Test
    void getBuilder_missingBuilderForRole_throwsResourceNotFoundException() {
        when(adminBuilder.supports()).thenReturn(RoleName.ADMIN);

        DashboardFactory factory = new DashboardFactory(List.of(adminBuilder));

        assertThatThrownBy(() -> factory.getBuilder(RoleName.TEACHER))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("TEACHER");
    }

    @Test
    void getBuilder_nullRole_throwsResourceNotFoundException() {
        DashboardFactory factory = new DashboardFactory(List.of());

        assertThatThrownBy(() -> factory.getBuilder(null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("null");
    }
}
