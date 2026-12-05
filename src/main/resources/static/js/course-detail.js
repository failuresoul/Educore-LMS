(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("courses.html");

    const params = new URLSearchParams(window.location.search);
    const courseId = Number(params.get("id"));
    if (!courseId) {
        EduCoreApi.showToast("Missing course id in URL.", "danger");
        return;
    }

    const user = EduCoreApi.getStoredUser();
    const isTeacher = EduCoreApi.hasRole(user, "TEACHER");
    const isAdmin = EduCoreApi.hasRole(user, "ADMIN");
    const canManage = isTeacher || isAdmin;

    const courseHeader = document.getElementById("courseHeader");
    const addModuleBtn = document.getElementById("addModuleBtn");
    const modulesAccordion = document.getElementById("modulesAccordion");
    const studentsTabItem = document.getElementById("studentsTabItem");
    const studentsTableBody = document.getElementById("studentsTableBody");
    const moduleModal = new bootstrap.Modal(document.getElementById("moduleModal"));
    const moduleForm = document.getElementById("moduleForm");

    let modulesList = [];

    if (canManage) {
        addModuleBtn.classList.remove("d-none");
        studentsTabItem.classList.remove("d-none");
    }

    moduleForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const payload = {
            title: document.getElementById("moduleTitleInput").value.trim(),
            description: document.getElementById("moduleDescriptionInput").value.trim()
        };
        try {
            await EduCoreApi.apiFetch(`/api/courses/${courseId}/modules`, { method: "POST", body: payload });
            EduCoreApi.showToast("Module created.", "success");
            moduleForm.reset();
            moduleModal.hide();
            await loadModules();
        } catch (_err) {
            // Toast shown by EduCoreApi.apiFetch
        }
    });

    async function loadCourseHeader() {
        try {
            const course = await EduCoreApi.apiFetch(`/api/courses/${courseId}`);
            const statusBadge = course.published
                ? `<span class="badge bg-success-subtle text-success">Published</span>`
                : `<span class="badge bg-secondary-subtle text-secondary">Draft</span>`;

            courseHeader.innerHTML = `
                <div class="d-flex flex-wrap justify-content-between align-items-start gap-3">
                    <div>
                        <div class="d-flex align-items-center gap-2 mb-1">
                            <span class="badge text-bg-primary">${EduCoreApi.escapeHtml(course.code)}</span>
                            ${statusBadge}
                            <span class="small text-muted">${course.credit} credits</span>
                        </div>
                        <h2 class="fw-bold mb-1">${EduCoreApi.escapeHtml(course.title)}</h2>
                        <p class="text-muted mb-2">${EduCoreApi.escapeHtml(course.description || "No description provided.")}</p>
                        <div class="small text-muted">
                            Instructor: <strong>${EduCoreApi.escapeHtml(course.teacherName || "TBA")}</strong>
                            &bull; Modules: ${course.moduleCount}
                            &bull; Enrolled: ${course.enrolledCount}
                        </div>
                    </div>
                    <div class="d-flex gap-2">
                        <a href="/assignments.html?courseId=${course.id}" class="btn btn-outline-primary btn-sm">
                            <i class="bi bi-journal-text me-1"></i> Assignments
                        </a>
                        <a href="/courses.html" class="btn btn-outline-secondary btn-sm">Back to Courses</a>
                    </div>
                </div>
            `;
        } catch (_err) {
            courseHeader.innerHTML = `<div class="text-danger">Unable to load course details.</div>`;
        }
    }

    async function loadModules() {
        if (!canManage) {
            modulesAccordion.innerHTML = `
                <div class="panel-card p-3 text-muted">
                    Module management is available to the course instructor. Use the Assignments tab to view coursework.
                </div>
            `;
            return;
        }

        try {
            modulesList = await EduCoreApi.apiFetch(`/api/courses/${courseId}/modules`);
            if (!modulesList || !modulesList.length) {
                modulesAccordion.innerHTML = `<div class="panel-card p-3 text-muted">No modules added yet.</div>`;
                return;
            }

            modulesAccordion.innerHTML = modulesList.map((mod, idx) => {
                const collapseId = `moduleCollapse-${mod.id}`;
                return `
                    <div class="accordion-item mb-2 border rounded overflow-hidden">
                        <h2 class="accordion-header">
                            <button class="accordion-button ${idx === 0 ? "" : "collapsed"}" type="button"
                                    data-bs-toggle="collapse" data-bs-target="#${collapseId}">
                                <span class="fw-semibold me-2">${idx + 1}. ${EduCoreApi.escapeHtml(mod.title)}</span>
                            </button>
                        </h2>
                        <div id="${collapseId}" class="accordion-collapse collapse ${idx === 0 ? "show" : ""}">
                            <div class="accordion-body">
                                <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
                                    <p class="text-muted small mb-0">${EduCoreApi.escapeHtml(mod.description || "")}</p>
                                    <div class="btn-group btn-group-sm">
                                        <button type="button" class="btn btn-outline-secondary" data-action="move-up" data-index="${idx}" ${idx === 0 ? "disabled" : ""}>
                                            <i class="bi bi-arrow-up"></i>
                                        </button>
                                        <button type="button" class="btn btn-outline-secondary" data-action="move-down" data-index="${idx}" ${idx === modulesList.length - 1 ? "disabled" : ""}>
                                            <i class="bi bi-arrow-down"></i>
                                        </button>
                                        <button type="button" class="btn btn-outline-danger" data-action="delete-module" data-id="${mod.id}">
                                            <i class="bi bi-trash"></i> Delete Module
                                        </button>
                                    </div>
                                </div>

                                <div id="materialsContainer-${mod.id}" class="mb-3">
                                    <div class="small text-muted">Loading materials...</div>
                                </div>

                                <form class="border-top pt-3 upload-material-form" data-module-id="${mod.id}">
                                    <h6 class="fw-semibold small mb-2">Upload Material</h6>
                                    <div class="row g-2 align-items-end">
                                        <div class="col-md-3">
                                            <label class="form-label small mb-1">Title</label>
                                            <input type="text" name="title" class="form-control form-control-sm" required>
                                        </div>
                                        <div class="col-md-3">
                                            <label class="form-label small mb-1">Description</label>
                                            <input type="text" name="description" class="form-control form-control-sm">
                                        </div>
                                        <div class="col-md-4">
                                            <label class="form-label small mb-1">File</label>
                                            <input type="file" name="file" class="form-control form-control-sm" required>
                                        </div>
                                        <div class="col-md-2">
                                            <button type="submit" class="btn btn-primary btn-sm w-100">Upload</button>
                                        </div>
                                    </div>
                                </form>
                            </div>
                        </div>
                    </div>
                `;
            }).join("");

            await Promise.all(modulesList.map((mod) => loadModuleMaterials(mod.id)));
        } catch (_err) {
            modulesAccordion.innerHTML = `<div class="text-danger">Failed to load modules.</div>`;
        }
    }

    async function loadModuleMaterials(moduleId) {
        const container = document.getElementById(`materialsContainer-${moduleId}`);
        if (!container) {
            return;
        }
        try {
            const materials = await EduCoreApi.apiFetch(`/api/modules/${moduleId}/materials`);
            if (!materials || !materials.length) {
                container.innerHTML = `<div class="small text-muted">No materials in this module yet.</div>`;
                return;
            }
            container.innerHTML = `
                <ul class="list-group list-group-flush">
                    ${materials.map((mat) => {
                        const iconClass = mat.fileType && mat.fileType.bootstrapIconClass
                            ? mat.fileType.bootstrapIconClass
                            : "bi-file-earmark";
                        const label = mat.fileType && mat.fileType.label ? mat.fileType.label : "File";
                        const sizeText = mat.sizeBytes ? `${Math.max(1, Math.round(mat.sizeBytes / 1024))} KB` : "";
                        const actionBtn = mat.type === "LINK"
                            ? `<a href="${EduCoreApi.escapeHtml(mat.url || "#")}" target="_blank" rel="noopener" class="btn btn-outline-primary btn-sm">Open Link</a>`
                            : `<button type="button" class="btn btn-outline-primary btn-sm" data-action="download-material" data-id="${mat.id}" data-filename="${EduCoreApi.escapeHtml(mat.originalFileName || mat.title)}">
                                    <i class="bi bi-download me-1"></i>Download
                               </button>`;
                        const deleteBtn = canManage
                            ? `<button type="button" class="btn btn-outline-danger btn-sm" data-action="delete-material" data-id="${mat.id}" data-module-id="${moduleId}">
                                    <i class="bi bi-trash"></i>
                               </button>`
                            : "";

                        return `
                            <li class="list-group-item d-flex flex-wrap justify-content-between align-items-center gap-2 px-0">
                                <div class="d-flex align-items-center gap-2">
                                    <i class="bi ${EduCoreApi.escapeHtml(iconClass)} fs-5 text-primary"></i>
                                    <div>
                                        <div class="fw-semibold">${EduCoreApi.escapeHtml(mat.title)}</div>
                                        <div class="small text-muted">
                                            ${EduCoreApi.escapeHtml(label)}${sizeText ? ` &bull; ${sizeText}` : ""}
                                            ${mat.description ? ` &bull; ${EduCoreApi.escapeHtml(mat.description)}` : ""}
                                        </div>
                                    </div>
                                </div>
                                <div class="d-flex gap-2">
                                    ${actionBtn}
                                    ${deleteBtn}
                                </div>
                            </li>
                        `;
                    }).join("")}
                </ul>
            `;
        } catch (_err) {
            container.innerHTML = `<div class="small text-danger">Failed to load materials.</div>`;
        }
    }

    async function loadStudents() {
        if (!canManage) {
            return;
        }
        try {
            const students = await EduCoreApi.apiFetch(`/api/courses/${courseId}/students`);
            if (!students || !students.length) {
                studentsTableBody.innerHTML = `<tr><td colspan="4" class="text-center text-muted py-3">No students enrolled yet.</td></tr>`;
                return;
            }
            studentsTableBody.innerHTML = students.map((s) => `
                <tr>
                    <td class="fw-semibold">${EduCoreApi.escapeHtml(s.studentName)}</td>
                    <td>${EduCoreApi.escapeHtml(s.studentEmail)}</td>
                    <td class="small text-muted">${s.enrolledAt ? new Date(s.enrolledAt).toLocaleString() : ""}</td>
                    <td><span class="badge bg-success-subtle text-success">${EduCoreApi.escapeHtml(s.status)}</span></td>
                </tr>
            `).join("");
        } catch (_err) {
            studentsTableBody.innerHTML = `<tr><td colspan="4" class="text-center text-danger py-3">Failed to load students.</td></tr>`;
        }
    }

    async function downloadProtectedFile(url, fallbackName) {
        const token = EduCoreApi.getToken();
        const response = await fetch(url, {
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
        link.download = fallbackName || "download";
        document.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(objectUrl);
    }

    document.addEventListener("submit", async (e) => {
        const form = e.target.closest(".upload-material-form");
        if (!form) {
            return;
        }
        e.preventDefault();
        const moduleId = Number(form.dataset.moduleId);
        const formData = new FormData(form);
        try {
            await EduCoreApi.apiFetch(`/api/modules/${moduleId}/materials`, {
                method: "POST",
                body: formData
            });
            EduCoreApi.showToast("Material uploaded.", "success");
            form.reset();
            await loadModuleMaterials(moduleId);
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

        try {
            if (action === "move-up" || action === "move-down") {
                const index = Number(btn.dataset.index);
                const swapWith = action === "move-up" ? index - 1 : index + 1;
                if (swapWith < 0 || swapWith >= modulesList.length) {
                    return;
                }
                const reordered = [...modulesList];
                const temp = reordered[index];
                reordered[index] = reordered[swapWith];
                reordered[swapWith] = temp;
                await EduCoreApi.apiFetch(`/api/courses/${courseId}/modules/reorder`, {
                    method: "PATCH",
                    body: { moduleIds: reordered.map((m) => m.id) }
                });
                EduCoreApi.showToast("Modules reordered.", "success");
                await loadModules();
            } else if (action === "delete-module") {
                const modId = Number(btn.dataset.id);
                if (!window.confirm("Delete this module and all its materials?")) {
                    return;
                }
                await EduCoreApi.apiFetch(`/api/courses/${courseId}/modules/${modId}`, { method: "DELETE" });
                EduCoreApi.showToast("Module deleted.", "info");
                await loadModules();
            } else if (action === "download-material") {
                await downloadProtectedFile(`/api/materials/${btn.dataset.id}/download`, btn.dataset.filename);
            } else if (action === "delete-material") {
                const matId = Number(btn.dataset.id);
                const moduleId = Number(btn.dataset.moduleId);
                await EduCoreApi.apiFetch(`/api/materials/${matId}`, { method: "DELETE" });
                EduCoreApi.showToast("Material deleted.", "info");
                await loadModuleMaterials(moduleId);
            }
        } catch (_err) {
            // Toast shown by EduCoreApi.apiFetch
        }
    });

    loadCourseHeader();
    loadModules();
    loadStudents();
})();
