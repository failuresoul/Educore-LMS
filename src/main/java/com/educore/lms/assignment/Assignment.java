package com.educore.lms.assignment;

import com.educore.lms.common.BaseEntity;
import com.educore.lms.course.Course;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "assignments")
public class Assignment extends BaseEntity {

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String instructions;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "max_marks", nullable = false)
    private double maxMarks;

    @Builder.Default
    @Column(name = "allow_late_submission", nullable = false)
    private boolean allowLateSubmission = false;

    @Builder.Default
    @Column(name = "late_penalty_percent", nullable = false)
    private double latePenaltyPercent = 0.0;

    @Builder.Default
    @Column(nullable = false)
    private boolean published = false;

    @Column(name = "storage_key")
    private String storageKey;

    @Column(name = "attachment_file_name")
    private String attachmentFileName;

    @Column(name = "attachment_content_type")
    private String attachmentContentType;
}
