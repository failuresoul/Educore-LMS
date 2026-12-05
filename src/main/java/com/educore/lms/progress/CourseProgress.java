package com.educore.lms.progress;

public record CourseProgress(
        Long courseId,
        String courseCode,
        String courseTitle,
        double credit,
        int assignmentsTotal,
        int assignmentsSubmitted,
        int assignmentsGraded,
        int quizzesTotal,
        int quizzesAttempted,
        double averageAssignmentPercent,
        double averageQuizPercent,
        double overallPercent,
        String letterGrade,
        double gradePoint,
        double completionPercent
) {
}
