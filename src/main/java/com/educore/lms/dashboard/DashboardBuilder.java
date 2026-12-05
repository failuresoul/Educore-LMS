package com.educore.lms.dashboard;

import com.educore.lms.user.RoleName;
import com.educore.lms.user.User;

public interface DashboardBuilder {

    RoleName supports();

    DashboardResponse build(User user);
}
