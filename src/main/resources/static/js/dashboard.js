(function (global) {
    "use strict";

    const api = global.EduCoreApi;
    const esc = api.escapeHtml;

    function renderRoleBadges(roles) {
        return (roles || [])
            .map((role) => `<span class="badge rounded-pill role-badge-${esc(role)} me-1">${esc(role)}</span>`)
            .join("");
    }

    function renderAdminDashboard(data) {
        const byRole = data.usersByRole || {};
        const latestRows = (data.latestUsers || []).length > 0
            ? data.latestUsers.map((u) => `
                <tr>
                    <td class="fw-medium">${esc(u.fullName)}</td>
                    <td>${esc(u.email)}</td>
                    <td>${renderRoleBadges(u.roles)}</td>
                    <td>
                        <span class="badge ${u.enabled ? "text-bg-success" : "text-bg-secondary"}">
                            ${u.enabled ? "Active" : "Disabled"}
                        </span>
                    </td>
                </tr>
            `).join("")
            : `<tr><td colspan="4" class="text-center text-muted py-4">No users found.</td></tr>`;

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center mb-4 gap-2">
                <div>
                    <span class="badge role-badge-ADMIN mb-1">ADMIN DASHBOARD</span>
                    <h2 class="fw-bold mb-0">Welcome back, ${esc(data.fullName)}</h2>
                </div>
                <a href="/admin-users.html" class="btn btn-primary">Manage Users</a>
            </div>

            <div class="row g-3 mb-4">
                <div class="col-6 col-md-4 col-lg-2">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Total Users</div>
                        <div class="stat-value mt-1">${esc(data.totalUsers)}</div>
                    </div>
                </div>
                <div class="col-6 col-md-4 col-lg-2">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Admins</div>
                        <div class="stat-value mt-1">${esc(byRole.ADMIN ?? 0)}</div>
                    </div>
                </div>
                <div class="col-6 col-md-4 col-lg-2">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Teachers</div>
                        <div class="stat-value mt-1">${esc(byRole.TEACHER ?? 0)}</div>
                    </div>
                </div>
                <div class="col-6 col-md-4 col-lg-2">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Students</div>
                        <div class="stat-value mt-1">${esc(byRole.STUDENT ?? 0)}</div>
                    </div>
                </div>
                <div class="col-6 col-md-4 col-lg-2">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Courses</div>
                        <div class="stat-value mt-1">${esc(data.totalCourses)}</div>
                    </div>
                </div>
                <div class="col-6 col-md-4 col-lg-2">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Enrollments</div>
                        <div class="stat-value mt-1">${esc(data.totalEnrollments)}</div>
                    </div>
                </div>
            </div>

            <div class="panel-card p-4">
                <div class="d-flex justify-content-between align-items-center mb-3">
                    <h5 class="fw-semibold mb-0">Latest 5 Users</h5>
                    <a href="/admin-users.html" class="small text-decoration-none">View all users &rarr;</a>
                </div>
                <div class="table-responsive">
                    <table class="table table-hover align-middle mb-0">
                        <thead class="table-light">
                            <tr>
                                <th>Full Name</th>
                                <th>Email</th>
                                <th>Roles</th>
                                <th>Status</th>
                            </tr>
                        </thead>
                        <tbody>${latestRows}</tbody>
                    </table>
                </div>
            </div>
        `;
    }

    function renderTeacherDashboard(data) {
        const courseRows = (data.courses || []).length > 0
            ? data.courses.map((c) => `
                <tr>
                    <td><span class="badge text-bg-light border">${esc(c.code)}</span></td>
                    <td class="fw-medium">${esc(c.title)}</td>
                    <td>
                        <span class="badge ${c.published ? "text-bg-success" : "text-bg-warning"}">
                            ${c.published ? "Published" : "Draft"}
                        </span>
                    </td>
                    <td class="text-end fw-semibold">${esc(c.enrolledStudents)}</td>
                </tr>
            `).join("")
            : `<tr><td colspan="4" class="text-center text-muted py-4">You have not created any courses yet.</td></tr>`;

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center mb-4 gap-2">
                <div>
                    <span class="badge role-badge-TEACHER mb-1">TEACHER DASHBOARD</span>
                    <h2 class="fw-bold mb-0">Welcome back, ${esc(data.fullName)}</h2>
                </div>
                <a href="/courses.html" class="btn btn-primary">Go to Courses</a>
            </div>

            <div class="row g-3 mb-4">
                <div class="col-md-4">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">My Courses</div>
                        <div class="stat-value mt-1">${esc(data.totalCourses)}</div>
                    </div>
                </div>
                <div class="col-md-4">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Enrolled Students</div>
                        <div class="stat-value mt-1">${esc(data.totalEnrolledStudents)}</div>
                    </div>
                </div>
                <div class="col-md-4">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Pending Submissions to Grade</div>
                        <div class="stat-value mt-1">${esc(data.pendingSubmissionsToGrade)}</div>
                    </div>
                </div>
            </div>

            <div class="panel-card p-4">
                <h5 class="fw-semibold mb-3">My Courses &amp; Enrollments</h5>
                <div class="table-responsive">
                    <table class="table table-hover align-middle mb-0">
                        <thead class="table-light">
                            <tr>
                                <th>Code</th>
                                <th>Title</th>
                                <th>Status</th>
                                <th class="text-end">Enrolled Students</th>
                            </tr>
                        </thead>
                        <tbody>${courseRows}</tbody>
                    </table>
                </div>
            </div>
        `;
    }

    function renderStudentDashboard(data) {
        const grade = data.overallGrade || { averagePercent: null, letterGrade: "N/A", gradePoint: 0 };
        const gradeText = grade.averagePercent !== null && grade.averagePercent !== undefined
            ? `${esc(grade.letterGrade)} (${Number(grade.gradePoint).toFixed(2)})`
            : "N/A";

        const courseCards = (data.enrolledCourses || []).length > 0
            ? data.enrolledCourses.map((c) => `
                <div class="col-md-6 col-lg-4">
                    <div class="stat-card p-3 h-100">
                        <span class="badge text-bg-light border mb-2">${esc(c.code)}</span>
                        <h6 class="fw-semibold mb-1">${esc(c.title)}</h6>
                        <div class="small text-muted">${esc(c.credit)} credits</div>
                    </div>
                </div>
            `).join("")
            : `<div class="col-12 text-muted">You are not enrolled in any courses yet. Visit <a href="/courses.html">Courses</a> to enroll.</div>`;

        const deadlineRows = (data.upcomingDeadlines || []).length > 0
            ? data.upcomingDeadlines.map((d) => `
                <li class="list-group-item d-flex justify-content-between align-items-center">
                    <div>
                        <span class="badge text-bg-secondary me-2">${esc(d.type)}</span>
                        <span class="fw-medium">${esc(d.title)}</span>
                        <span class="text-muted small ms-1">(${esc(d.courseCode)})</span>
                    </div>
                    <span class="small text-muted">${esc(d.dueAt)}</span>
                </li>
            `).join("")
            : `<li class="list-group-item text-muted">No upcoming deadlines right now.</li>`;

        return `
            <div class="d-flex flex-wrap justify-content-between align-items-center mb-4 gap-2">
                <div>
                    <span class="badge role-badge-STUDENT mb-1">STUDENT DASHBOARD</span>
                    <h2 class="fw-bold mb-0">Welcome back, ${esc(data.fullName)}</h2>
                </div>
                <a href="/courses.html" class="btn btn-primary">Browse Courses</a>
            </div>

            <div class="row g-3 mb-4">
                <div class="col-md-4">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Enrolled Courses</div>
                        <div class="stat-value mt-1">${esc(data.enrolledCourseCount)}</div>
                    </div>
                </div>
                <div class="col-md-4">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Upcoming Deadlines</div>
                        <div class="stat-value mt-1">${(data.upcomingDeadlines || []).length}</div>
                    </div>
                </div>
                <div class="col-md-4">
                    <div class="stat-card p-3 h-100">
                        <div class="stat-label">Overall Grade</div>
                        <div class="stat-value mt-1">${gradeText}</div>
                    </div>
                </div>
            </div>

            <div class="panel-card p-4 mb-4">
                <h5 class="fw-semibold mb-3">My Enrolled Courses</h5>
                <div class="row g-3">${courseCards}</div>
            </div>

            <div class="panel-card p-4">
                <h5 class="fw-semibold mb-3">Upcoming Deadlines</h5>
                <ul class="list-group list-group-flush">${deadlineRows}</ul>
            </div>
        `;
    }

    async function loadDashboard() {
        if (!api.requireAuth()) {
            return;
        }
        api.renderNavbar("dashboard.html");

        const container = document.getElementById("dashboardContent");
        try {
            const data = await api.apiFetch("/api/dashboard/me");
            if (data.role === "ADMIN") {
                container.innerHTML = renderAdminDashboard(data);
            } else if (data.role === "TEACHER") {
                container.innerHTML = renderTeacherDashboard(data);
            } else {
                container.innerHTML = renderStudentDashboard(data);
            }
        } catch (_err) {
            container.innerHTML = `
                <div class="alert alert-danger mb-0">
                    Unable to load dashboard data. Please refresh or try again later.
                </div>
            `;
        }
    }

    document.addEventListener("DOMContentLoaded", loadDashboard);
})(window);
