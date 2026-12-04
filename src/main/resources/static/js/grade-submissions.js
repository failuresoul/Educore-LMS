(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("assignments.html");

    const user = EduCoreApi.getStoredUser();
    const canGrade = EduCoreApi.hasRole(user, "TEACHER") || EduCoreApi.hasRole(user, "ADMIN");

    const params = new URLSearchParams(window.location.search);
    const assignmentId = Number(params.get("assignmentId"));

    const assignmentHeader = document.getElementById("assignmentHeader");
    const tableBody = document.getElementById("submissionsTableBody");

    if (!assignmentId) {
        EduCoreApi.showToast("Missing assignmentId in URL.", "danger");
        return;
    }

    if (!canGrade) {
        assignmentHeader.innerHTML = `<div class="text-danger">Only instructors and administrators can grade submissions.</div>`;
        tableBody.innerHTML = "";
        return;
    }

    let maxMarks = 100;

    async function loadAssignment() {
        try {
            const a = await EduCoreApi.apiFetch(`/api/assignments/${assignmentId}`);
            maxMarks = a.maxMarks || 100;
            assignmentHeader.innerHTML = `
                <div class="d-flex flex-wrap justify-content-between align-items-start gap-2">
                    <div>
                        <span class="badge text-bg-light mb-1">${EduCoreApi.escapeHtml(a.courseTitle || "Course")}</span>
                        <h3 class="fw-bold mb-1">${EduCoreApi.escapeHtml(a.title)}</h3>
                        <div class="small text-muted">
                            Max Marks: <strong>${a.maxMarks}</strong>
                            &bull; Due: <strong>${new Date(a.dueAt).toLocaleString()}</strong>
                            &bull; Late Penalty: <strong>${a.latePenaltyPercent}%</strong>
                        </div>
                    </div>
                    <a href="/assignments.html?courseId=${a.courseId}" class="btn btn-outline-secondary btn-sm">Back to Assignments</a>
                </div>
            `;
        } catch (_err) {
            assignmentHeader.innerHTML = `<div class="text-danger">Failed to load assignment details.</div>`;
        }
    }

    async function loadSubmissions() {
        try {
            const submissions = await EduCoreApi.apiFetch(`/api/assignments/${assignmentId}/submissions`);
            if (!submissions || !submissions.length) {
                tableBody.innerHTML = `<tr><td colspan="6" class="text-center text-muted py-4">No submissions received yet.</td></tr>`;
                return;
            }

            tableBody.innerHTML = submissions.map((s) => {
                const statusBadge = s.status === "GRADED"
                    ? `<span class="badge bg-success-subtle text-success">GRADED</span>`
                    : `<span class="badge bg-primary-subtle text-primary">${EduCoreApi.escapeHtml(s.status)}</span>`;
                const lateBadge = s.late
                    ? `<span class="badge bg-danger-subtle text-danger ms-1">LATE</span>`
                    : "";
                const resultText = s.finalMarks !== null && s.finalMarks !== undefined
                    ? `<strong>${s.finalMarks}</strong> / ${maxMarks} <span class="badge text-bg-light ms-1">${EduCoreApi.escapeHtml(s.letterGrade || "-")}</span>`
                    : `<span class="text-muted">Ungraded</span>`;

                return `
                    <tr>
                        <td>
                            <div class="fw-semibold">${EduCoreApi.escapeHtml(s.studentName)}</div>
                            <div class="small text-muted">${EduCoreApi.escapeHtml(s.studentEmail)}</div>
                        </td>
                        <td class="small text-muted">${s.submittedAt ? new Date(s.submittedAt).toLocaleString() : ""}</td>
                        <td>${statusBadge}${lateBadge}</td>
                        <td>
                            <button type="button" class="btn btn-outline-primary btn-sm"
                                    data-action="download" data-id="${s.id}"
                                    data-filename="${EduCoreApi.escapeHtml(s.originalFileName || "submission")}">
                                <i class="bi bi-download me-1"></i>${EduCoreApi.escapeHtml(s.originalFileName || "Download")}
                            </button>
                        </td>
                        <td>${resultText}</td>
                        <td>
                            <form class="grade-form d-flex flex-wrap gap-2 align-items-center" data-id="${s.id}">
                                <input type="number" name="marksObtained" class="form-control form-control-sm"
                                       style="width: 90px;" min="0" max="${maxMarks}" step="0.5"
                                       placeholder="Marks" value="${s.marksObtained ?? ""}" required>
                                <input type="text" name="feedback" class="form-control form-control-sm flex-grow-1"
                                       style="min-width: 130px;" placeholder="Feedback"
                                       value="${EduCoreApi.escapeHtml(s.feedback || "")}">
                                <button type="submit" class="btn btn-success btn-sm">Save</button>
                            </form>
                        </td>
                    </tr>
                `;
            }).join("");
        } catch (_err) {
            tableBody.innerHTML = `<tr><td colspan="6" class="text-center text-danger py-4">Failed to load submissions.</td></tr>`;
        }
    }

    async function downloadSubmission(submissionId, filename) {
        const token = EduCoreApi.getToken();
        const response = await fetch(`/api/submissions/${submissionId}/download`, {
            headers: token ? { Authorization: `Bearer ${token}` } : {}
        });
        if (!response.ok) {
            let msg = "Download failed";
            try {
                const err = await response.json();
                msg = err.message || msg;
            } catch (_e) {
                // ignore
            }
            EduCoreApi.showToast(msg, "danger");
            return;
        }
        const blob = await response.blob();
        const objectUrl = URL.createObjectURL(blob);
        const link = document.createElement("a");
        link.href = objectUrl;
        link.download = filename || "submission";
        document.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(objectUrl);
    }

    document.addEventListener("click", async (e) => {
        const btn = e.target.closest("button[data-action='download']");
        if (!btn) {
            return;
        }
        await downloadSubmission(btn.dataset.id, btn.dataset.filename);
    });

    document.addEventListener("submit", async (e) => {
        const form = e.target.closest(".grade-form");
        if (!form) {
            return;
        }
        e.preventDefault();
        const submissionId = Number(form.dataset.id);
        const marksInput = form.querySelector("input[name='marksObtained']");
        const feedbackInput = form.querySelector("input[name='feedback']");

        const payload = {
            marksObtained: Number(marksInput.value),
            feedback: feedbackInput.value.trim()
        };

        try {
            await EduCoreApi.apiFetch(`/api/submissions/${submissionId}/grade`, {
                method: "PATCH",
                body: payload
            });
            EduCoreApi.showToast("Submission graded.", "success");
            await loadSubmissions();
        } catch (_err) {
            // Toast shown by EduCoreApi.apiFetch
        }
    });

    async function init() {
        await loadAssignment();
        await loadSubmissions();
    }

    init();
})();
