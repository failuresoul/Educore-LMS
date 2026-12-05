package com.educore.lms.config;

import com.educore.lms.enrollment.EnrollmentRepository;
import com.educore.lms.enrollment.EnrollmentStatus;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Configuration;

/**
 * Registers application-level Micrometer gauges exposed to Prometheus.
 */
@Configuration
public class EducoreMetricsConfig {

    public EducoreMetricsConfig(MeterRegistry meterRegistry, EnrollmentRepository enrollmentRepository) {
        Gauge.builder(
                        "educore.enrollments.active",
                        enrollmentRepository,
                        repo -> repo.countByStatus(EnrollmentStatus.ACTIVE)
                )
                .description("Current number of active student enrollments")
                .register(meterRegistry);
    }
}
