(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("assignments.html");

    const user = EduCoreApi.getStoredUser();
    const isTeacher = EduCoreApi.hasRole(user, "TEACHER");
    const isAdmin = EduCoreApi.hasRole(user, "ADMIN");
    const isStudent = EduCoreApi.hasRole(user, "STUDENT");
    const canManage = isTeacher || isAdmin;

    const params = new URLSearchParams(window.location.search);
    let selectedCourseId = params.get("courseId") ? Number(params.get("courseId")) : null;

    const courseSelect = document.getElementById("courseSelect");
    const openCreateBtn = document.getElementById("openCreateAssignmentBtn");
    const assignmentsList = document.getElementById("assignmentsList");

    const assignmentModal = new bootstrap.Modal(document.getElementById("assignmentModal"));
    const assignmentForm = document.getElementById("assignmentForm");
    const assignmentModalLabel = document.getElementById("assignmentModalLabel");
    const assignmentIdInput = document.getElementById("assignmentIdInput");
    const titleInput = document.getElementById("assignmentTitleInput");
    const instructionsInput = document.getElementById("assignmentInstructionsInput");
    const dueAtInput = document.getElementById("assignmentDueAtInput");
    const maxMarksInput = document.getElementById("assignmentMaxMarksInput");
    const penaltyInput = document.getElementById("assignmentPenaltyInput");
    const allowLateInput = document.getElementById("assignmentAllowLateInput");
    const fileInput = document.getElementById("assignmentFileInput");
    const currentFileHint = document.getElementById("assignmentCurrentFile");

    let assignmentsCache = [];

    if (canManage) {
        openCreateBtn.classList.remove("d-none");
    }

    openCreateBtn.addEventListener("click", () => {
        assignmentModalLabel.textContent = "Create Assignment";
        assignmentIdInput.value = "";
        assignmentForm.reset();
        maxMarksInput.value = "100";
        penaltyInput.value = "0";
        currentFileHint.classList.add("d-none");
        currentFileHint.textContent = "";
    });

    /** Value for an <input type="datetime-local">, in the browser's own time zone (not UTC). */
    function toLocalInputValue(isoDate) {
        const d = new Date(isoDate);
        const pad = (n) => String(n).padStart(2, "0");
        return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
    }

    function attachmentBlock(a) {
        if (!a.attachmentUrl) {
            return "";
        }
        const name = a.attachmentFileName || "Assignment file";
        return `
            <div class="assignment-attachment mt-2">
                <span class="icon-chip icon-chip-sm chip-sky"><i class="bi bi-paperclip"></i></span>
                <span class="flex-grow-1 min-w-0">
                    <span class="d-block small text-muted">Attached by teacher</span>
                    <span class="d-block fw-semibold text-truncate">${EduCoreApi.escapeHtml(name)}</span>
                </span>
                <button type="button" class="btn btn-outline-primary btn-sm text-nowrap" data-action="download-attachment"
                        data-id="${a.id}" data-filename="${EduCoreApi.escapeHtml(name)}">
                    <i class="bi bi-download me-1"></i>Download
                </button>
            </div>
        `;
    }

    courseSelect.addEventListener("change", () => {
        selectedCourseId = courseSelect.value ? Number(courseSelect.value) : null;
        if (selectedCourseId) {
            const url = new URL(window.location.href);
            url.searchParams.set("courseId", String(selectedCourseId));
            window.history.replaceState({}, "", url);
            loadAssignments();
        } else {
            assignmentsList.innerHTML = `<div class="panel-card p-4 text-center text-muted">Select a course to view assignments.</div>`;
        }
    });

    assignmentForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!selectedCourseId) {
            EduCoreApi.showToast("Please select a course first.", "warning");
            return;
        }

        const id = assignmentIdInput.value;
        const dueDate = new Date(dueAtInput.value);
        const payload = {
            title: titleInput.value.trim(),
            instructions: instructionsInput.value.trim(),
            dueAt: dueDate.toISOString(),
            maxMarks: Number(maxMarksInput.value),
            allowLateSubmission: allowLateInput.checked,
            latePenaltyPercent: Number(penaltyInput.value || 0)
        };

        const file = fileInput.files && fileInput.files[0];

        try {
            if (file) {
                const formData = new FormData();
                formData.append("assignment", new Blob([JSON.stringify(payload)], { type: "application/json" }));
                formData.append("file", file);
                if (id) {
                    await EduCoreApi.apiFetch(`/api/assignments/${id}`, { method: "PUT", body: formData });
                } else {
                    await EduCoreApi.apiFetch(`/api/courses/${selectedCourseId}/assignments`, { method: "POST", body: formData });
                }
            } else {
                if (id) {
                    await EduCoreApi.apiFetch(`/api/assignments/${id}`, { method: "PUT", body: payload });
                } else {
                    await EduCoreApi.apiFetch(`/api/courses/${selectedCourseId}/assignments`, { method: "POST", body: payload });
                }
            }
            EduCoreApi.showToast(id ? "Assignment updated." : "Assignment created.", "success");
            assignmentModal.hide();
            await loadAssignments();
        } catch (_err) {
            // Toast shown by EduCoreApi.apiFetch
        }
    });

    function formatCountdown(isoDate) {
        const diffMs = new Date(isoDate).getTime() - Date.now();
        if (diffMs <= 0) {
            return `<span class="badge bg-danger-subtle text-danger">Past due</span>`;
        }
        const totalMinutes = Math.floor(diffMs / 60000);
        const days = Math.floor(totalMinutes / (60 * 24));
        const hours = Math.floor((totalMinutes % (60 * 24)) / 60);
        const mins = totalMinutes % 60;
        if (days > 0) {
            return `<span class="badge bg-info-subtle text-info">Due in ${days}d ${hours}h</span>`;
        }
        if (hours > 0) {
            return `<span class="badge bg-warning-subtle text-warning">Due in ${hours}h ${mins}m</span>`;
        }
        return `<span class="badge bg-danger-subtle text-danger">Due in ${mins}m</span>`;
    }

    async function loadCourseSelector() {
        try {
            const courses = await EduCoreApi.apiFetch("/api/courses/my");
            if (courses && courses.length > 0) {
                courseSelect.innerHTML = `<option value="">Select a course...</option>` + courses
                    .map((c) => `<option value="${c.id}" ${c.id === selectedCourseId ? "selected" : ""}>${EduCoreApi.escapeHtml(c.code)} — ${EduCoreApi.escapeHtml(c.title)}</option>`)
                    .join("");
                if (!selectedCourseId) {
                    selectedCourseId = courses[0].id;
                    courseSelect.value = String(selectedCourseId);
                }
            }
        } catch (_err) {
            // ignore
        }
    }

    async function loadAssignments() {
        if (!selectedCourseId) {
            assignmentsList.innerHTML = `<div class="panel-card p-4 text-center text-muted">Select a course to view assignments.</div>`;
            return;
        }
        try {
            assignmentsCache = await EduCoreApi.apiFetch(`/api/courses/${selectedCourseId}/assignments`);
            if (!assignmentsCache || !assignmentsCache.length) {
                assignmentsList.innerHTML = `<div class="panel-card p-4 text-center text-muted">No assignments found for this course.</div>`;
                return;
            }

            const studentSubmissions = new Map();
            if (isStudent) {
                await Promise.all(assignmentsCache.map(async (a) => {
                    try {
                        const subs = await EduCoreApi.apiFetch(`/api/assignments/${a.id}/submissions`, { suppressToast: true });
                        if (subs && subs.length > 0) {
                            studentSubmissions.set(a.id, subs[0]);
                        }
                    } catch (_e) {
                        // ignore
                    }
                }));
            }

            assignmentsList.innerHTML = assignmentsCache.map((a) => {
                const pubBadge = a.published
                    ? `<span class="badge bg-success-subtle text-success">Published</span>`
                    : `<span class="badge bg-secondary-subtle text-secondary">Draft</span>`;
                const lateBadge = a.allowLateSubmission
                    ? `<span class="badge bg-warning-subtle text-warning">Late allowed (${a.latePenaltyPercent}% penalty)</span>`
                    : `<span class="badge bg-light text-dark border">No late submission</span>`;

                const teacherActions = canManage ? `
                    <div class="d-flex flex-wrap gap-2 mt-3">
                        <a href="/grade-submissions.html?assignmentId=${a.id}" class="btn btn-primary btn-sm">
                            <i class="bi bi-check2-square me-1"></i>Grade Submissions
                        </a>
                        ${!a.published ? `<button type="button" class="btn btn-outline-success btn-sm" data-action="publish" data-id="${a.id}">Publish</button>` : ""}
                        <button type="button" class="btn btn-outline-secondary btn-sm" data-action="edit" data-id="${a.id}">Edit</button>
                        <button type="button" class="btn btn-outline-danger btn-sm" data-action="delete" data-id="${a.id}">Delete</button>
                    </div>
                ` : "";

                let studentBlock = "";
                if (isStudent) {
                    const sub = studentSubmissions.get(a.id);
                    const subSummary = sub ? `
                        <div class="alert alert-light border mt-3 mb-2 py-2 px-3 small">
                            <div class="d-flex flex-wrap justify-content-between align-items-center gap-2">
                                <div>
                                    <strong>Your Submission:</strong>
                                    <button type="button" class="btn btn-link btn-sm p-0 align-baseline text-decoration-none"
                                            data-action="download-submission" data-id="${sub.id}"
                                            data-filename="${EduCoreApi.escapeHtml(sub.originalFileName || "submission")}">
                                        <i class="bi bi-download me-1"></i>${EduCoreApi.escapeHtml(sub.originalFileName || "Download")}
                                    </button>
                                    <span class="badge bg-primary-subtle text-primary ms-1">${EduCoreApi.escapeHtml(sub.status)}</span>
                                    ${sub.late ? `<span class="badge bg-danger-subtle text-danger ms-1">LATE</span>` : ""}
                                </div>
                                <div>
                                    ${sub.finalMarks !== null && sub.finalMarks !== undefined
                                        ? `<strong>Marks:</strong> ${sub.finalMarks} / ${a.maxMarks} (${EduCoreApi.escapeHtml(sub.letterGrade || "-")})`
                                        : `<span class="text-muted">Awaiting grade</span>`}
                                </div>
                            </div>
                            ${sub.feedback ? `<div class="mt-1 text-muted"><strong>Feedback:</strong> ${EduCoreApi.escapeHtml(sub.feedback)}</div>` : ""}
                        </div>
                    ` : "";

                    // Mirror the server rules so students are not offered an upload that will be rejected
                    const pastDue = new Date(a.dueAt).getTime() <= Date.now();
                    let lockReason = null;
                    if (sub && sub.status !== "SUBMITTED") {
                        lockReason = "This submission has been graded, so it can no longer be changed.";
                    } else if (sub && pastDue) {
                        lockReason = "The deadline has passed, so resubmission is closed.";
                    } else if (pastDue && !a.allowLateSubmission) {
                        lockReason = "Submissions are closed for this assignment.";
                    }
                    studentBlock = lockReason ? `
                        ${subSummary}
                        <div class="small text-muted mt-2"><i class="bi bi-lock me-1"></i>${lockReason}</div>
                    ` : `
                        ${subSummary}
                        <form class="submit-assignment-form row g-2 align-items-center mt-2" data-assignment-id="${a.id}">
                            <div class="col-sm-8 col-md-6">
                                <input type="file" name="file" class="form-control form-control-sm" required>
                            </div>
                            <div class="col-auto">
                                <button type="submit" class="btn btn-primary btn-sm">${sub ? "Resubmit File" : "Submit File"}</button>
                            </div>
                        </form>
                    `;
                }

                return `
                    <div class="panel-card p-3 p-md-4">
                        <div class="d-flex flex-wrap justify-content-between align-items-start gap-2">
                            <div>
                                <div class="d-flex flex-wrap align-items-center gap-2 mb-1">
                                    <h5 class="fw-bold mb-0">${EduCoreApi.escapeHtml(a.title)}</h5>
                                    ${pubBadge}
                                    ${formatCountdown(a.dueAt)}
                                    ${lateBadge}
                                </div>
                                <p class="text-muted mb-2" style="white-space: pre-line;">${EduCoreApi.escapeHtml(a.instructions || "No instructions provided.")}</p>
                                <div class="small text-muted">
                                    Due: <strong>${new Date(a.dueAt).toLocaleString()}</strong>
                                    &bull; Max Marks: <strong>${a.maxMarks}</strong>
                                </div>
                            </div>
                        </div>
                        ${attachmentBlock(a)}
                        ${teacherActions}
                        ${studentBlock}
                    </div>
                `;
            }).join("");
        } catch (_err) {
            assignmentsList.innerHTML = `<div class="panel-card p-4 text-center text-danger">Failed to load assignments.</div>`;
        }
    }

    document.addEventListener("submit", async (e) => {
        const form = e.target.closest(".submit-assignment-form");
        if (!form) {
            return;
        }
        e.preventDefault();
        const assignmentId = Number(form.dataset.assignmentId);
        const formData = new FormData(form);
        try {
            await EduCoreApi.apiFetch(`/api/assignments/${assignmentId}/submissions`, {
                method: "POST",
                body: formData
            });
            EduCoreApi.showToast("Submission uploaded successfully.", "success");
            await loadAssignments();
        } catch (_err) {
            // Toast shown by EduCoreApi.apiFetch
        }
    });

    document.addEventListener("click", async (e) => {
        const btn = e.target.closest("button[data-action]");
        if (!btn) {
            return;
        }
        const action = btn.dataset.action;
        const id = Number(btn.dataset.id);

        try {
            if (action === "download-attachment") {
                btn.disabled = true;
                try {
                    await EduCoreApi.downloadFile(`/api/assignments/${id}/attachment`, btn.dataset.filename);
                } finally {
                    btn.disabled = false;
                }
            } else if (action === "download-submission") {
                btn.disabled = true;
                try {
                    await EduCoreApi.downloadFile(`/api/submissions/${id}/download`, btn.dataset.filename);
                } finally {
                    btn.disabled = false;
                }
            } else if (action === "remove-attachment") {
                btn.disabled = true;
                try {
                    await EduCoreApi.apiFetch(`/api/assignments/${id}/attachment`, { method: "DELETE" });
                    EduCoreApi.showToast("Attachment removed.", "info");
                    currentFileHint.classList.add("d-none");
                    currentFileHint.textContent = "";
                    await loadAssignments();
                } finally {
                    btn.disabled = false;
                }
            } else if (action === "publish") {
                await EduCoreApi.apiFetch(`/api/assignments/${id}/publish`, { method: "PATCH" });
                EduCoreApi.showToast("Assignment published and students notified.", "success");
                await loadAssignments();
            } else if (action === "delete") {
                if (!window.confirm("Delete this assignment?")) {
                    return;
                }
                await EduCoreApi.apiFetch(`/api/assignments/${id}`, { method: "DELETE" });
                EduCoreApi.showToast("Assignment deleted.", "info");
                await loadAssignments();
            } else if (action === "edit") {
                const a = assignmentsCache.find((item) => item.id === id);
                if (!a) {
                    return;
                }
                assignmentModalLabel.textContent = "Edit Assignment";
                assignmentIdInput.value = String(a.id);
                titleInput.value = a.title;
                instructionsInput.value = a.instructions || "";
                dueAtInput.value = toLocalInputValue(a.dueAt);
                fileInput.value = "";
                if (a.attachmentUrl) {
                    currentFileHint.innerHTML = `
                        <i class="bi bi-paperclip me-1"></i>Current file: <strong>${EduCoreApi.escapeHtml(a.attachmentFileName || "attachment")}</strong>. Choose a new file only to replace it.
                        <button type="button" class="btn btn-link btn-sm text-danger p-0 ms-2 align-baseline"
                                data-action="remove-attachment" data-id="${a.id}">Remove file</button>
                    `;
                    currentFileHint.classList.remove("d-none");
                } else {
                    currentFileHint.classList.add("d-none");
                    currentFileHint.textContent = "";
                }
                maxMarksInput.value = String(a.maxMarks);
                penaltyInput.value = String(a.latePenaltyPercent || 0);
                allowLateInput.checked = Boolean(a.allowLateSubmission);
                assignmentModal.show();
            }
        } catch (_err) {
            // Toast shown by EduCoreApi.apiFetch
        }
    });

    async function init() {
        await loadCourseSelector();
        await loadAssignments();
    }

    init();
})();
