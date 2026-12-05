package com.educore.lms.dashboard;

import com.educore.lms.user.RoleName;

public sealed interface DashboardResponse
        permits AdminDashboardResponse, TeacherDashboardResponse, StudentDashboardResponse {

    RoleName role();

    String fullName();

    String email();
}
