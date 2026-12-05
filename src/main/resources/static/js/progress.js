(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("progress.html");

    const api = EduCoreApi;
    const esc = api.escapeHtml;
    const POLL_MS = 30000;

    const user = api.getStoredUser();
    const app = document.getElementById("progressApp");
    const lastUpdated = document.getElementById("lastUpdated");

    let lastSnapshot = null;
    let pollTimer = null;

    if (!api.hasRole(user, "STUDENT")) {
        app.innerHTML = `
            <div class="panel-card p-4 text-center text-muted">
                Progress tracking is for students. Teachers can review grades from
                <a href="/assignments.html">Assignments</a> and <a href="/quizzes.html">Quizzes</a>.
            </div>`;
        return;
    }

    function pct(value) {
        const n = Number(value) || 0;
        return Number.isInteger(n) ? n : Number(n.toFixed(1));
    }

    function barClass(value) {
        if (value >= 80) {
            return "bg-success";
        }
        if (value >= 50) {
            return "bg-primary";
        }
        if (value >= 25) {
            return "bg-warning";
        }
        return "bg-danger";
    }

    function progressBar(value, label) {
        const v = Math.min(100, Math.max(0, pct(value)));
        return `
            <div class="progress" role="progressbar" aria-label="${esc(label)}" aria-valuenow="${v}" aria-valuemin="0" aria-valuemax="100" style="height: 0.9rem;">
                <div class="progress-bar ${barClass(v)}" style="width: ${v}%">${v >= 12 ? `${v}%` : ""}</div>
            </div>
        `;
    }

    function renderOverall(data) {
        return `
            <div class="row g-3 mb-4">
                <div class="col-md-4">
                    <div class="stat-card p-4 h-100 text-center">
                        <div class="stat-label">Overall grade</div>
                        <div class="display-4 fw-bold text-primary">${esc(data.overallLetterGrade || "—")}</div>
                        <div class="small text-muted">across ${data.courses.length} course${data.courses.length === 1 ? "" : "s"}</div>
                    </div>
                </div>
                <div class="col-6 col-md-4">
                    <div class="stat-card p-4 h-100 text-center">
                        <div class="stat-label">Average score</div>
                        <div class="stat-value">${pct(data.overallAveragePercent)}%</div>
                        <div class="mt-2">${progressBar(data.overallAveragePercent, "Overall average")}</div>
                    </div>
                </div>
                <div class="col-6 col-md-4">
                    <div class="stat-card p-4 h-100 text-center">
                        <div class="stat-label">CGPA</div>
                        <div class="stat-value">${Number(data.overallCgpa || 0).toFixed(2)}</div>
                        <div class="small text-muted">credit-weighted</div>
                    </div>
                </div>
            </div>
        `;
    }

    function renderCourses(courses) {
        if (!courses.length) {
            return `<div class="panel-card p-4 text-center text-muted mb-4">You are not enrolled in any courses yet. <a href="/courses.html">Browse courses</a>.</div>`;
        }
        return `
            <h5 class="fw-bold mb-3">Courses</h5>
            <div class="row g-3 mb-4">
                ${courses.map((c) => `
                    <div class="col-lg-6">
                        <div class="panel-card p-3 p-md-4 h-100">
                            <div class="d-flex justify-content-between align-items-start gap-2 mb-3">
                                <div>
                                    <div class="small text-muted">${esc(c.courseCode)} &bull; ${pct(c.credit)} credits</div>
                                    <a href="/course-detail.html?id=${c.courseId}" class="fw-bold text-decoration-none">${esc(c.courseTitle)}</a>
                                </div>
                                <div class="text-end">
                                    <div class="fs-4 fw-bold text-primary lh-1">${esc(c.letterGrade || "—")}</div>
                                    <div class="small text-muted">${pct(c.overallPercent)}%</div>
                                </div>
                            </div>
                            <div class="d-flex justify-content-between small mb-1">
                                <span class="fw-semibold">Completion</span><span>${pct(c.completionPercent)}%</span>
                            </div>
                            ${progressBar(c.completionPercent, `${c.courseCode} completion`)}
                            <div class="row g-2 mt-2 small text-muted">
                                <div class="col-6">
                                    <i class="bi bi-file-earmark-text me-1"></i>Assignments:
                                    <strong class="text-body">${c.assignmentsSubmitted}/${c.assignmentsTotal}</strong> submitted
                                    ${c.assignmentsGraded ? `<div>Avg ${pct(c.averageAssignmentPercent)}% (${c.assignmentsGraded} graded)</div>` : ""}
                                </div>
                                <div class="col-6">
                                    <i class="bi bi-ui-checks me-1"></i>Quizzes:
                                    <strong class="text-body">${c.quizzesAttempted}/${c.quizzesTotal}</strong> attempted
                                    ${c.quizzesAttempted ? `<div>Avg best ${pct(c.averageQuizPercent)}%</div>` : ""}
                                </div>
                            </div>
                        </div>
                    </div>
                `).join("")}
            </div>
        `;
    }

    function taskLink(task) {
        return task.type === "QUIZ"
            ? `/take-quiz.html?quizId=${task.itemId}`
            : `/assignments.html?courseId=${task.courseId}`;
    }

    function dueText(task) {
        if (!task.dueAt) {
            return `<span class="text-muted">No deadline</span>`;
        }
        const due = new Date(task.dueAt);
        const hours = (due.getTime() - Date.now()) / 3600000;
        let relative;
        if (task.overdue) {
            relative = "overdue";
        } else if (hours < 24) {
            relative = `in ${Math.max(1, Math.round(hours))}h`;
        } else {
            relative = `in ${Math.round(hours / 24)}d`;
        }
        return `${esc(due.toLocaleString())} <span class="small ${task.overdue ? "fw-semibold" : "text-muted"}">(${relative})</span>`;
    }

    function renderTasks(tasks) {
        const sorted = tasks.slice().sort((a, b) => {
            if (a.overdue !== b.overdue) {
                return a.overdue ? -1 : 1;
            }
            return new Date(a.dueAt || 8.64e15) - new Date(b.dueAt || 8.64e15);
        });
        const overdueCount = tasks.filter((t) => t.overdue).length;

        return `
            <div class="d-flex flex-wrap align-items-center gap-2 mb-3">
                <h5 class="fw-bold mb-0">Pending tasks</h5>
                <span class="badge bg-primary-subtle text-primary">${tasks.length}</span>
                ${overdueCount ? `<span class="badge bg-danger">${overdueCount} overdue</span>` : ""}
            </div>
            <div class="panel-card overflow-hidden">
                ${sorted.length ? `
                    <div class="table-responsive">
                        <table class="table align-middle mb-0">
                            <thead class="table-light">
                                <tr><th>Task</th><th>Type</th><th>Course</th><th>Due</th><th class="text-end"></th></tr>
                            </thead>
                            <tbody>
                                ${sorted.map((t) => `
                                    <tr class="${t.overdue ? "table-danger" : ""}">
                                        <td class="fw-semibold ${t.overdue ? "text-danger" : ""}">
                                            ${t.overdue ? `<i class="bi bi-exclamation-triangle-fill me-1"></i>` : ""}${esc(t.title)}
                                        </td>
                                        <td><span class="badge ${t.type === "QUIZ" ? "bg-info-subtle text-info" : "bg-primary-subtle text-primary"}">${t.type === "QUIZ" ? "Quiz" : "Assignment"}</span></td>
                                        <td class="small">${esc(t.courseCode)}</td>
                                        <td class="small ${t.overdue ? "text-danger" : ""}">${dueText(t)}</td>
                                        <td class="text-end">
                                            <a href="${taskLink(t)}" class="btn btn-sm ${t.overdue ? "btn-danger" : "btn-outline-primary"}">
                                                ${t.type === "QUIZ" ? "Take quiz" : "Submit"}
                                            </a>
                                        </td>
                                    </tr>
                                `).join("")}
                            </tbody>
                        </table>
                    </div>
                ` : `<div class="p-4 text-center text-muted"><i class="bi bi-check2-all me-1"></i>Nothing pending. You're all caught up!</div>`}
            </div>
        `;
    }

    function render(data) {
        app.innerHTML = renderOverall(data) + renderCourses(data.courses || []) + renderTasks(data.pendingTasks || []);
    }

    async function refresh(initial = false) {
        try {
            const data = await api.apiFetch("/api/progress/me", { suppressToast: !initial });
            const snapshot = JSON.stringify(data);
            // Skip re-rendering when nothing changed, so the page does not flicker every 30 s
            if (snapshot !== lastSnapshot) {
                lastSnapshot = snapshot;
                render(data);
            }
            lastUpdated.textContent = `Updated ${new Date().toLocaleTimeString()} · refreshes every 30 s`;
        } catch (_err) {
            if (initial) {
                app.innerHTML = `<div class="panel-card p-4 text-center text-danger">Failed to load your progress.</div>`;
            } else {
                lastUpdated.textContent = `Could not refresh at ${new Date().toLocaleTimeString()}; retrying...`;
            }
        }
    }

    function startPolling() {
        stopPolling();
        pollTimer = setInterval(() => refresh(false), POLL_MS);
    }

    function stopPolling() {
        if (pollTimer) {
            clearInterval(pollTimer);
            pollTimer = null;
        }
    }

    // Pause polling in background tabs; refresh immediately when the tab is shown again
    document.addEventListener("visibilitychange", () => {
        if (document.hidden) {
            stopPolling();
        } else {
            refresh(false);
            startPolling();
        }
    });

    refresh(true);
    startPolling();
})();
