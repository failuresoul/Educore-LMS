package com.educore.lms.common.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class GradeScaleTest {

    @Test
    void letterFor_boundaryValues_returnsExpectedGrades() {
        assertThat(GradeScale.INSTANCE.letterFor(100.0)).isEqualTo("A+");
        assertThat(GradeScale.INSTANCE.letterFor(80.0)).isEqualTo("A+");
        assertThat(GradeScale.INSTANCE.letterFor(79.9)).isEqualTo("A");
        assertThat(GradeScale.INSTANCE.letterFor(75.0)).isEqualTo("A");
        assertThat(GradeScale.INSTANCE.letterFor(70.0)).isEqualTo("A-");
        assertThat(GradeScale.INSTANCE.letterFor(65.0)).isEqualTo("B+");
        assertThat(GradeScale.INSTANCE.letterFor(60.0)).isEqualTo("B");
        assertThat(GradeScale.INSTANCE.letterFor(55.0)).isEqualTo("B-");
        assertThat(GradeScale.INSTANCE.letterFor(50.0)).isEqualTo("C+");
        assertThat(GradeScale.INSTANCE.letterFor(45.0)).isEqualTo("C");
        assertThat(GradeScale.INSTANCE.letterFor(40.0)).isEqualTo("D");
        assertThat(GradeScale.INSTANCE.letterFor(39.9)).isEqualTo("F");
        assertThat(GradeScale.INSTANCE.letterFor(0.0)).isEqualTo("F");
    }

    @Test
    void gradePointFor_boundaryValues_returnsExpectedPoints() {
        assertThat(GradeScale.INSTANCE.gradePointFor(80.0)).isEqualTo(4.00);
        assertThat(GradeScale.INSTANCE.gradePointFor(79.9)).isEqualTo(3.75);
        assertThat(GradeScale.INSTANCE.gradePointFor(40.0)).isEqualTo(2.00);
        assertThat(GradeScale.INSTANCE.gradePointFor(39.9)).isEqualTo(0.00);
    }

    @Test
    void letterFor_percentAbove100_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> GradeScale.INSTANCE.letterFor(100.1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GradeScale.INSTANCE.gradePointFor(101.0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void letterFor_percentBelow0_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> GradeScale.INSTANCE.letterFor(-0.1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GradeScale.INSTANCE.gradePointFor(-5.0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void instance_enumSingleton_alwaysReturnsSameInstanceAndImmutableTable() {
        GradeScale first = GradeScale.INSTANCE;
        GradeScale second = GradeScale.valueOf("INSTANCE");

        assertThat(first).isSameAs(second);
        assertThat(GradeScale.values()).hasSize(1);

        List<GradeScale.GradeBand> table = first.getTable();
        assertThat(table).hasSize(10);
        assertThatThrownBy(() -> table.add(new GradeScale.GradeBand(0, 0, "X", 0.0)))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
