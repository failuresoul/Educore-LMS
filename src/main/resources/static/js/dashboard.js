(function (global) {
    "use strict";

    const api = global.EduCoreApi;
    const esc = api.escapeHtml;

    // ----------------------------------------------------------- helpers

    function greeting() {
        const hour = new Date().getHours();
        if (hour < 12) {
            return "Good morning";
        }
        return hour < 18 ? "Good afternoon" : "Good evening";
    }

    function firstName(fullName) {
        return String(fullName || "").trim().split(/\s+/)[0] || "there";
    }

    function todayLabel() {
        return new Date().toLocaleDateString(undefined, { weekday: "long", month: "long", day: "numeric" });
    }

    function welcomeBanner(data, subtitle, actions) {
        return `
            <div class="welcome-banner mb-4 reveal">
                <div class="d-flex flex-wrap justify-content-between align-items-center gap-3">
                    <div>
                        <div class="small text-soft mb-1"><i class="bi bi-calendar3 me-1"></i>${esc(todayLabel())}</div>
                        <h2 class="mb-1">${greeting()}, ${esc(firstName(data.fullName))}</h2>
                        <p class="text-soft mb-0">${subtitle}</p>
                    </div>
                    <div class="d-flex flex-wrap gap-2">${actions}</div>
                </div>
            </div>
        `;
    }

    /** A stat card; numeric values animate up via EduCoreUI.countUp. */
    function statCard({ label, value, icon, chip, hint, decimals = 0, suffix = "", text = null, col = "col-6 col-xl-3", delay = 0 }) {
        const numeric = text === null && Number.isFinite(Number(value));
        const valueHtml = numeric
            ? `<span data-count-to="${Number(value)}" data-decimals="${decimals}" data-suffix="${esc(suffix)}">0</span>`
            : esc(text ?? value ?? "—");
        return `
            <div class="${col}">
                <div class="stat-card p-3 h-100 reveal reveal-delay-${delay}">
                    <div class="d-flex justify-content-between align-items-start gap-2">
                        <div class="min-w-0">
                            <div class="stat-label">${esc(label)}</div>
                            <div class="stat-value mt-1">${valueHtml}</div>
                        </div>
                        <span class="icon-chip icon-chip-sm ${chip}"><i class="bi ${icon}"></i></span>
                    </div>
                    ${hint ? `<div class="small text-muted mt-2">${hint}</div>` : ""}
                </div>
            </div>
        `;
    }

    function panel(title, icon, body, link = "") {
        return `
            <div class="panel-card p-4 h-100 reveal">
                <div class="d-flex justify-content-between align-items-center mb-3 gap-2">
                    <h5 class="fw-semibold mb-0"><i class="bi ${icon} text-primary me-2"></i>${title}</h5>
                    ${link}
                </div>
                ${body}
            </div>
        `;
    }

    function emptyState(icon, message) {
        return `<div class="empty-state py-4"><i class="bi ${icon}"></i>${message}</div>`;
    }

    function roleBadges(roles) {
        return (roles || [])
            .map((role) => `<span class="badge rounded-pill role-badge-${esc(role)} me-1">${esc(role)}</span>`)
            .join("");
    }

    function formatDate(iso) {
        if (!iso) {
            return "—";
        }
        return new Date(iso).toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" });
    }

    /** Human countdown for a deadline, with a colour that gets warmer as it gets closer. */
    function dueInfo(iso) {
        const ms = new Date(iso).getTime() - Date.now();
        const hours = ms / 3600000;
        if (!Number.isFinite(hours)) {
            return { label: "", variant: "secondary" };
        }
        if (hours < 0) {
            return { label: "Overdue", variant: "danger" };
        }
        if (hours < 24) {
            return { label: `Due in ${Math.max(1, Math.round(hours))}h`, variant: "danger" };
        }
        const days = Math.round(hours / 24);
        return { label: `Due in ${days} day${days === 1 ? "" : "s"}`, variant: days <= 3 ? "warning" : "primary" };
    }

    // ----------------------------------------------------------- admin

    function renderAdminDashboard(data) {
        const byRole = data.usersByRole || {};
        const total = Number(data.totalUsers) || 0;
        const users = data.latestUsers || [];

        const roleRows = [
            ["ADMIN", "Admins", "bg-danger"],
            ["TEACHER", "Teachers", "bg-primary"],
            ["STUDENT", "Students", "bg-success"]
        ].map(([key, label, bar]) => {
            const count = Number(byRole[key] ?? 0);
            const pct = total > 0 ? Math.round((count / total) * 100) : 0;
            return `
                <div class="mb-3">
                    <div class="d-flex justify-content-between small mb-1">
                        <span class="fw-medium">${label}</span>
                        <span class="text-muted">${count} &middot; ${pct}%</span>
                    </div>
                    <div class="progress" role="progressbar" aria-label="${label}" aria-valuenow="${pct}" aria-valuemin="0" aria-valuemax="100">
                        <div class="progress-bar ${bar}" style="width:${pct}%"></div>
                    </div>
                </div>
            `;
        }).join("");

        const userRows = users.length > 0
            ? users.map((u) => `
                <tr>
                    <td>
                        <div class="d-flex align-items-center gap-2">
                            ${api.avatarHtml(u.fullName)}
                            <div class="min-w-0">
                                <div class="fw-semibold text-truncate">${esc(u.fullName)}</div>
                                <div class="small text-muted text-truncate">${esc(u.email)}</div>
                            </div>
                        </div>
                    </td>
                    <td>${roleBadges(u.roles)}</td>
                    <td>
                        <span class="badge rounded-pill ${u.enabled ? "text-bg-success" : "text-bg-secondary"}">
                            <i class="bi ${u.enabled ? "bi-check-circle" : "bi-slash-circle"} me-1"></i>${u.enabled ? "Active" : "Disabled"}
                        </span>
                    </td>
                    <td class="text-muted small text-nowrap">${esc(formatDate(u.createdAt))}</td>
                </tr>
            `).join("")
            : `<tr><td colspan="4">${emptyState("bi-people", "No users yet.")}</td></tr>`;

        return `
            ${welcomeBanner(data, "Here is what is happening across EduCore today.", `
                <a href="/admin-users.html" class="btn btn-white"><i class="bi bi-people me-1"></i>Manage users</a>
                <a href="/courses.html" class="btn btn-glass"><i class="bi bi-journal-bookmark me-1"></i>Courses</a>
            `)}

            <div class="row g-3 mb-4">
                ${statCard({ label: "Total users", value: data.totalUsers, icon: "bi-people", chip: "chip-indigo", hint: `${esc(byRole.STUDENT ?? 0)} students, ${esc(byRole.TEACHER ?? 0)} teachers` })}
                ${statCard({ label: "Courses", value: data.totalCourses, icon: "bi-journal-bookmark", chip: "chip-cyan", delay: 1 })}
                ${statCard({ label: "Enrollments", value: data.totalEnrollments, icon: "bi-person-check", chip: "chip-emerald", delay: 2 })}
                ${statCard({ label: "Admins", value: byRole.ADMIN ?? 0, icon: "bi-shield-lock", chip: "chip-rose", delay: 3 })}
            </div>

            <div class="row g-3">
                <div class="col-lg-8">
                    ${panel("Newest members", "bi-person-plus", `
                        <div class="table-responsive">
                            <table class="table table-hover align-middle mb-0">
                                <thead>
                                    <tr><th>User</th><th>Roles</th><th>Status</th><th>Joined</th></tr>
                                </thead>
                                <tbody>${userRows}</tbody>
                            </table>
                        </div>
                    `, `<a href="/admin-users.html" class="small fw-semibold text-decoration-none">View all <i class="bi bi-arrow-right"></i></a>`)}
                </div>
                <div class="col-lg-4">
                    ${panel("Users by role", "bi-pie-chart", total > 0 ? roleRows : emptyState("bi-pie-chart", "No users yet."))}
                </div>
            </div>
        `;
    }

    // ----------------------------------------------------------- teacher

    function renderTeacherDashboard(data) {
        const courses = data.courses || [];
        const published = courses.filter((c) => c.published).length;
        const pending = Number(data.pendingSubmissionsToGrade) || 0;

        const courseCards = courses.length > 0
            ? courses.map((c) => `
                <div class="col-md-6">
                    <a href="/course-detail.html?id=${encodeURIComponent(c.id)}" class="course-card d-block p-3 h-100 text-decoration-none text-reset" style="--course-hue:${api.hueOf(c.code)}">
                        <div class="d-flex justify-content-between align-items-center mb-2 gap-2">
                            <span class="course-code">${esc(c.code)}</span>
                            <span class="badge rounded-pill ${c.published ? "text-bg-success" : "text-bg-warning"}">${c.published ? "Published" : "Draft"}</span>
                        </div>
                        <div class="fw-semibold line-clamp-2 mb-2">${esc(c.title)}</div>
                        <div class="small text-muted"><i class="bi bi-people me-1"></i>${esc(c.enrolledStudents)} enrolled</div>
                    </a>
                </div>
            `).join("")
            : `<div class="col-12">${emptyState("bi-journal-plus", `You have not created any courses yet.<div class="mt-3"><a href="/courses.html" class="btn btn-primary btn-sm">Create a course</a></div>`)}</div>`;

        const quickLinks = [
            ["/assignments.html", "bi-clipboard-check", "chip-amber", "Grade submissions", pending > 0 ? `${pending} waiting for you` : "All caught up"],
            ["/quizzes.html", "bi-patch-question", "chip-violet", "Quizzes", "Create and review quizzes"],
            ["/notices.html", "bi-megaphone", "chip-sky", "Post a notice", "Reach your students"],
            ["/forum.html", "bi-chat-dots", "chip-emerald", "Forum", "Join the discussion"]
        ].map(([href, icon, chip, title, sub]) => `
            <a href="${href}" class="deadline-item">
                <span class="icon-chip icon-chip-sm ${chip}"><i class="bi ${icon}"></i></span>
                <span class="flex-grow-1 min-w-0">
                    <span class="d-block fw-semibold">${title}</span>
                    <span class="small text-muted">${sub}</span>
                </span>
                <i class="bi bi-chevron-right text-muted"></i>
            </a>
        `).join("");

        return `
            ${welcomeBanner(data,
                pending > 0
                    ? `You have <strong>${pending}</strong> submission${pending === 1 ? "" : "s"} waiting to be graded.`
                    : "You are all caught up on grading. Nice work!",
                `
                <a href="/assignments.html" class="btn btn-white"><i class="bi bi-clipboard-check me-1"></i>Grade work</a>
                <a href="/courses.html" class="btn btn-glass"><i class="bi bi-journal-bookmark me-1"></i>My courses</a>
            `)}

            <div class="row g-3 mb-4">
                ${statCard({ label: "My courses", value: data.totalCourses, icon: "bi-journal-bookmark", chip: "chip-indigo", hint: `${published} published`, col: "col-sm-6 col-xl-4" })}
                ${statCard({ label: "Enrolled students", value: data.totalEnrolledStudents, icon: "bi-people", chip: "chip-emerald", col: "col-sm-6 col-xl-4", delay: 1 })}
                ${statCard({ label: "Pending to grade", value: pending, icon: "bi-hourglass-split", chip: pending > 0 ? "chip-amber" : "chip-slate", col: "col-sm-12 col-xl-4", delay: 2 })}
            </div>

            <div class="row g-3">
                <div class="col-lg-8">
                    ${panel("My courses", "bi-journal-bookmark", `<div class="row g-3">${courseCards}</div>`,
                        `<a href="/courses.html" class="small fw-semibold text-decoration-none">All courses <i class="bi bi-arrow-right"></i></a>`)}
                </div>
                <div class="col-lg-4">
                    ${panel("Quick actions", "bi-lightning-charge", `<div class="vstack gap-1">${quickLinks}</div>`)}
                </div>
            </div>
        `;
    }

    // ----------------------------------------------------------- student

    function renderStudentDashboard(data) {
        const grade = data.overallGrade || { averagePercent: null, letterGrade: "N/A", gradePoint: 0 };
        const hasGrade = grade.averagePercent !== null && grade.averagePercent !== undefined;
        const deadlines = data.upcomingDeadlines || [];
        const courses = data.enrolledCourses || [];
        const credits = courses.reduce((sum, c) => sum + (Number(c.credit) || 0), 0);

        const courseCards = courses.length > 0
            ? courses.map((c) => `
                <div class="col-md-6">
                    <a href="/course-detail.html?id=${encodeURIComponent(c.id)}" class="course-card d-block p-3 h-100 text-decoration-none text-reset" style="--course-hue:${api.hueOf(c.code)}">
                        <span class="course-code mb-2">${esc(c.code)}</span>
                        <div class="fw-semibold line-clamp-2 mb-2">${esc(c.title)}</div>
                        <div class="small text-muted"><i class="bi bi-award me-1"></i>${esc(c.credit)} credits</div>
                    </a>
                </div>
            `).join("")
            : `<div class="col-12">${emptyState("bi-journal-plus", `You are not enrolled in any courses yet.<div class="mt-3"><a href="/courses.html" class="btn btn-primary btn-sm">Browse courses</a></div>`)}</div>`;

        const deadlineItems = deadlines.length > 0
            ? deadlines.map((d) => {
                const due = dueInfo(d.dueAt);
                const isQuiz = String(d.type).toUpperCase().includes("QUIZ");
                return `
                    <a href="${isQuiz ? "/quizzes.html" : "/assignments.html"}" class="deadline-item">
                        <span class="icon-chip icon-chip-sm ${isQuiz ? "chip-violet" : "chip-amber"}">
                            <i class="bi ${isQuiz ? "bi-patch-question" : "bi-clipboard-check"}"></i>
                        </span>
                        <span class="flex-grow-1 min-w-0">
                            <span class="d-block fw-semibold text-truncate">${esc(d.title)}</span>
                            <span class="small text-muted">${esc(d.courseCode)} &middot; ${esc(formatDate(d.dueAt))}</span>
                        </span>
                        <span class="badge rounded-pill text-bg-${due.variant} bg-opacity-75 text-nowrap">${esc(due.label)}</span>
                    </a>
                `;
            }).join("")
            : emptyState("bi-calendar-check", "No upcoming deadlines. Enjoy the calm!");

        return `
            ${welcomeBanner(data,
                deadlines.length > 0
                    ? `You have <strong>${deadlines.length}</strong> upcoming deadline${deadlines.length === 1 ? "" : "s"}. Keep it up!`
                    : "No deadlines coming up. A good time to get ahead.",
                `
                <a href="/progress.html" class="btn btn-white"><i class="bi bi-graph-up-arrow me-1"></i>My progress</a>
                <a href="/courses.html" class="btn btn-glass"><i class="bi bi-search me-1"></i>Browse courses</a>
            `)}

            <div class="row g-3 mb-4">
                ${statCard({ label: "Enrolled courses", value: data.enrolledCourseCount, icon: "bi-journal-bookmark", chip: "chip-indigo", hint: `${credits} total credits` })}
                ${statCard({ label: "Upcoming deadlines", value: deadlines.length, icon: "bi-calendar-event", chip: deadlines.length > 0 ? "chip-amber" : "chip-slate", delay: 1 })}
                ${statCard({ label: "Average score", value: hasGrade ? grade.averagePercent : null, text: hasGrade ? null : "—", decimals: 1, suffix: "%", icon: "bi-bar-chart", chip: "chip-emerald", delay: 2 })}
                ${statCard({ label: "Overall grade", text: hasGrade ? grade.letterGrade : "N/A", icon: "bi-trophy", chip: "chip-violet", hint: hasGrade ? `GPA ${Number(grade.gradePoint).toFixed(2)}` : "No graded work yet", delay: 3 })}
            </div>

            <div class="row g-3">
                <div class="col-lg-7">
                    ${panel("My courses", "bi-journal-bookmark", `<div class="row g-3">${courseCards}</div>`,
                        `<a href="/courses.html" class="small fw-semibold text-decoration-none">All courses <i class="bi bi-arrow-right"></i></a>`)}
                </div>
                <div class="col-lg-5">
                    ${panel("Upcoming deadlines", "bi-calendar-event", `<div class="vstack gap-1">${deadlineItems}</div>`)}
                </div>
            </div>
        `;
    }

    // ----------------------------------------------------------- load

    async function loadDashboard() {
        if (!api.requireAuth()) {
            return;
        }
        api.renderNavbar("dashboard.html");

        const container = document.getElementById("dashboardContent");
        try {
            const data = await api.apiFetch("/api/dashboard/me");
            container.removeAttribute("aria-busy");
            if (data.role === "ADMIN") {
                container.innerHTML = renderAdminDashboard(data);
            } else if (data.role === "TEACHER") {
                container.innerHTML = renderTeacherDashboard(data);
            } else {
                container.innerHTML = renderStudentDashboard(data);
            }
            if (global.EduCoreUI) {
                global.EduCoreUI.reveal(container);
                global.EduCoreUI.countUp(container);
            }
        } catch (_err) {
            container.innerHTML = `
                <div class="panel-card">
                    ${emptyState("bi-exclamation-triangle", `Unable to load dashboard data.<div class="mt-3"><button type="button" class="btn btn-outline-primary btn-sm" onclick="location.reload()"><i class="bi bi-arrow-clockwise me-1"></i>Try again</button></div>`)}
                </div>
            `;
        }
    }

    document.addEventListener("DOMContentLoaded", loadDashboard);
})(window);
