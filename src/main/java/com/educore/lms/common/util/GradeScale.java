package com.educore.lms.common.util;

import java.util.List;

/**
 * Design Pattern: Singleton - Single thread-safe, serialization-safe KUET grading policy shared across quizzes, assignments, and progress.
 *
 * <p>Implemented as a Java {@code enum} singleton ({@link #INSTANCE}) because the JVM guarantees
 * thread-safe initialization, serialization safety, and reflection resistance, ensuring a single
 * authoritative grading policy across quizzes, assignments, and progress calculations.
 *
 * <p>Note: All Spring {@code @Service} beans in EduCore LMS are also Spring singleton-scoped by
 * default within the application context.
 */
public enum GradeScale {

    INSTANCE;

    public record GradeBand(int minPercent, int maxPercent, String letter, double gradePoint) {
    }

    private static final List<GradeBand> TABLE = List.of(
            new GradeBand(80, 100, "A+", 4.00),
            new GradeBand(75, 79, "A", 3.75),
            new GradeBand(70, 74, "A-", 3.50),
            new GradeBand(65, 69, "B+", 3.25),
            new GradeBand(60, 64, "B", 3.00),
            new GradeBand(55, 59, "B-", 2.75),
            new GradeBand(50, 54, "C+", 2.50),
            new GradeBand(45, 49, "C", 2.25),
            new GradeBand(40, 44, "D", 2.00),
            new GradeBand(0, 39, "F", 0.00)
    );

    public String letterFor(double percent) {
        return bandFor(percent).letter();
    }

    public double gradePointFor(double percent) {
        return bandFor(percent).gradePoint();
    }

    public List<GradeBand> getTable() {
        return TABLE;
    }

    private GradeBand bandFor(double percent) {
        if (Double.isNaN(percent) || percent < 0.0 || percent > 100.0) {
            throw new IllegalArgumentException("Percentage must be between 0 and 100, got: " + percent);
        }
        for (GradeBand band : TABLE) {
            if (percent >= band.minPercent()) {
                return band;
            }
        }
        return TABLE.getLast();
    }
}
