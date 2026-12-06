(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("courses.html");

    const user = EduCoreApi.getStoredUser();
    const isTeacher = EduCoreApi.hasRole(user, "TEACHER");
    const isAdmin = EduCoreApi.hasRole(user, "ADMIN");
    const isStudent = EduCoreApi.hasRole(user, "STUDENT");
    const canManageCourses = isTeacher || isAdmin;

    const openCreateBtn = document.getElementById("openCreateCourseBtn");
    const myCoursesSection = document.getElementById("myCoursesSection");
    const myCoursesHeading = document.getElementById("myCoursesHeading");
    const myCoursesGrid = document.getElementById("myCoursesGrid");
    const catalogGrid = document.getElementById("catalogGrid");
    const searchForm = document.getElementById("courseSearchForm");
    const searchInput = document.getElementById("courseSearchInput");
    const pageInfo = document.getElementById("catalogPageInfo");
    const prevBtn = document.getElementById("catalogPrevBtn");
    const nextBtn = document.getElementById("catalogNextBtn");

    const courseModalEl = document.getElementById("courseModal");
    const courseModal = new bootstrap.Modal(courseModalEl);
    const courseForm = document.getElementById("courseForm");
    const courseModalLabel = document.getElementById("courseModalLabel");
    const courseIdInput = document.getElementById("courseIdInput");
    const courseCodeInput = document.getElementById("courseCodeInput");
    const courseTitleInput = document.getElementById("courseTitleInput");
    const courseDescriptionInput = document.getElementById("courseDescriptionInput");
    const courseCreditInput = document.getElementById("courseCreditInput");
    const coursePublishedInput = document.getElementById("coursePublishedInput");

    let currentPage = 0;
    let totalPages = 1;
    let currentSearch = "";
    let enrolledCourseIds = new Set();
    let myCoursesCache = [];

    if (isAdmin) {
        openCreateBtn.classList.remove("d-none");
        myCoursesHeading.textContent = "All Courses (including drafts)";
    } else if (canManageCourses) {
        openCreateBtn.classList.remove("d-none");
        myCoursesHeading.textContent = "My Teaching Courses";
    } else if (isStudent) {
        myCoursesHeading.textContent = "My Enrolled Courses";
    }

    openCreateBtn.addEventListener("click", () => {
        courseModalLabel.textContent = "Create Course";
        courseIdInput.value = "";
        courseForm.reset();
        courseCreditInput.value = "3.0";
    });

    searchForm.addEventListener("submit", (e) => {
        e.preventDefault();
        currentSearch = searchInput.value.trim();
        currentPage = 0;
        loadCatalog();
    });

    prevBtn.addEventListener("click", () => {
        if (currentPage > 0) {
            currentPage -= 1;
            loadCatalog();
        }
    });

    nextBtn.addEventListener("click", () => {
        if (currentPage + 1 < totalPages) {
            currentPage += 1;
            loadCatalog();
        }
    });

    courseForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const id = courseIdInput.value;
        const payload = {
            code: courseCodeInput.value.trim(),
            title: courseTitleInput.value.trim(),
            description: courseDescriptionInput.value.trim(),
            credit: Number(courseCreditInput.value),
            published: coursePublishedInput.checked
        };

        try {
            if (id) {
                await EduCoreApi.apiFetch(`/api/courses/${id}`, { method: "PUT", body: payload });
                EduCoreApi.showToast("Course updated successfully.", "success");
            } else {
                await EduCoreApi.apiFetch("/api/courses", { method: "POST", body: payload });
                EduCoreApi.showToast("Course created successfully.", "success");
            }
            courseModal.hide();
            await refreshAll();
        } catch (_err) {
            // Toast already shown by EduCoreApi.apiFetch
        }
    });

    async function loadMyCourses() {
        try {
            const courses = await EduCoreApi.apiFetch("/api/courses/my");
            myCoursesCache = courses || [];
            enrolledCourseIds = new Set(myCoursesCache.map((c) => c.id));

            if (myCoursesCache.length > 0 || canManageCourses) {
                myCoursesSection.classList.remove("d-none");
                renderMyCourses(myCoursesCache);
            } else {
                myCoursesSection.classList.add("d-none");
            }
        } catch (_err) {
            myCoursesSection.classList.add("d-none");
        }
    }

    function renderMyCourses(courses) {
        if (!courses.length) {
            myCoursesGrid.innerHTML = `<div class="col-12"><div class="panel-card empty-state py-4"><i class="bi bi-journal-plus"></i>No courses yet.</div></div>`;
            return;
        }
        myCoursesGrid.innerHTML = courses.map((course) => {
            const statusBadge = course.published
                ? `<span class="badge bg-success-subtle text-success">Published</span>`
                : `<span class="badge bg-secondary-subtle text-secondary">Draft</span>`;

            const teacherActions = canManageCourses ? `
                <div class="d-flex flex-wrap gap-1 mt-2">
                    <button type="button" class="btn btn-outline-secondary btn-sm" data-action="edit" data-id="${course.id}">Edit</button>
                    <button type="button" class="btn btn-outline-${course.published ? "warning" : "success"} btn-sm" data-action="toggle-publish" data-id="${course.id}" data-published="${!course.published}">
                        ${course.published ? "Unpublish" : "Publish"}
                    </button>
                    <button type="button" class="btn btn-outline-danger btn-sm" data-action="delete" data-id="${course.id}">Delete</button>
                </div>
            ` : `
                <div class="mt-2">
                    <button type="button" class="btn btn-outline-danger btn-sm" data-action="drop" data-id="${course.id}">Drop Course</button>
                </div>
            `;

            return `
                <div class="col-md-6 col-lg-4 reveal">
                    <div class="course-card p-3 pt-4 h-100 d-flex flex-column justify-content-between" style="--course-hue:${EduCoreApi.hueOf(course.code)}">
                        <div>
                            <div class="d-flex justify-content-between align-items-center mb-2">
                                <span class="course-code"><i class="bi bi-journal-bookmark"></i>${EduCoreApi.escapeHtml(course.code)}</span>
                                ${statusBadge}
                            </div>
                            <h6 class="fw-bold mb-1">
                                <a href="/course-detail.html?id=${course.id}" class="course-title-link">${EduCoreApi.escapeHtml(course.title)}</a>
                            </h6>
                            <p class="small text-muted mb-3 line-clamp-2">${EduCoreApi.escapeHtml(course.description || "No description")}</p>
                            ${isAdmin ? `<div class="small text-muted mb-2"><i class="bi bi-person-video3 me-1"></i>${EduCoreApi.escapeHtml(course.teacherName || "No teacher")}</div>` : ""}
                            <div class="d-flex flex-wrap gap-3 small text-muted">
                                <span><i class="bi bi-award me-1"></i>${course.credit} credits</span>
                                <span><i class="bi bi-collection me-1"></i>${course.moduleCount} modules</span>
                                <span><i class="bi bi-people me-1"></i>${course.enrolledCount} enrolled</span>
                            </div>
                        </div>
                        <div class="mt-3 pt-3 border-top">
                            <div class="d-flex gap-2">
                                <a href="/course-detail.html?id=${course.id}" class="btn btn-primary btn-sm">Open <i class="bi bi-arrow-right ms-1"></i></a>
                                <a href="/assignments.html?courseId=${course.id}" class="btn btn-outline-primary btn-sm">Assignments</a>
                            </div>
                            ${teacherActions}
                        </div>
                    </div>
                </div>
            `;
        }).join("");
    }

    async function loadCatalog() {
        const params = new URLSearchParams({ page: String(currentPage), size: "12" });
        if (currentSearch) {
            params.set("search", currentSearch);
        }
        try {
            const pageData = await EduCoreApi.apiFetch(`/api/courses?${params.toString()}`);
            const courses = pageData.content || [];
            totalPages = Math.max(1, pageData.totalPages || 1);
            pageInfo.textContent = `Page ${currentPage + 1} of ${totalPages}`;
            prevBtn.disabled = currentPage <= 0;
            nextBtn.disabled = currentPage + 1 >= totalPages;

            if (!courses.length) {
                catalogGrid.innerHTML = `<div class="col-12"><div class="empty-state"><i class="bi bi-search"></i>No published courses found.</div></div>`;
                return;
            }

            catalogGrid.innerHTML = courses.map((course) => {
                const isEnrolled = enrolledCourseIds.has(course.id);
                const studentBtn = isStudent
                    ? (isEnrolled
                        ? `<button type="button" class="btn btn-outline-danger btn-sm" data-action="drop" data-id="${course.id}">Drop</button>`
                        : `<button type="button" class="btn btn-success btn-sm" data-action="enroll" data-id="${course.id}">Enroll</button>`)
                    : "";

                return `
                    <div class="col-md-6 col-lg-4 reveal">
                        <div class="course-card p-3 pt-4 h-100 d-flex flex-column justify-content-between" style="--course-hue:${EduCoreApi.hueOf(course.code)}">
                            <div>
                                <div class="d-flex justify-content-between align-items-center mb-2">
                                    <span class="course-code"><i class="bi bi-journal-bookmark"></i>${EduCoreApi.escapeHtml(course.code)}</span>
                                    ${isEnrolled ? `<span class="badge bg-success-subtle text-success"><i class="bi bi-check2 me-1"></i>Enrolled</span>` : `<span class="small text-muted">${course.credit} credits</span>`}
                                </div>
                                <h6 class="fw-bold mb-1">
                                    <a href="/course-detail.html?id=${course.id}" class="course-title-link">${EduCoreApi.escapeHtml(course.title)}</a>
                                </h6>
                                <p class="small text-muted mb-3 line-clamp-2">${EduCoreApi.escapeHtml(course.description || "No description")}</p>
                                <div class="d-flex align-items-center gap-2 small text-muted">
                                    ${EduCoreApi.avatarHtml(course.teacherName || "TBA", "avatar-sm")}
                                    <span>${EduCoreApi.escapeHtml(course.teacherName || "Instructor TBA")}</span>
                                </div>
                            </div>
                            <div class="d-flex gap-2 mt-3 pt-3 border-top">
                                <a href="/course-detail.html?id=${course.id}" class="btn btn-outline-primary btn-sm">Details</a>
                                ${studentBtn}
                            </div>
                        </div>
                    </div>
                `;
            }).join("");
        } catch (_err) {
            catalogGrid.innerHTML = `<div class="col-12"><div class="empty-state"><i class="bi bi-exclamation-triangle"></i>Failed to load courses.</div></div>`;
        }
    }

    document.addEventListener("click", async (e) => {
        const btn = e.target.closest("button[data-action]");
        if (!btn) {
            return;
        }
        const action = btn.dataset.action;
        const id = Number(btn.dataset.id);

        try {
            if (action === "enroll") {
                await EduCoreApi.apiFetch(`/api/courses/${id}/enroll`, { method: "POST" });
                EduCoreApi.showToast("Enrolled in course.", "success");
                await refreshAll();
            } else if (action === "drop") {
                await EduCoreApi.apiFetch(`/api/courses/${id}/enroll`, { method: "DELETE" });
                EduCoreApi.showToast("Dropped from course.", "info");
                await refreshAll();
            } else if (action === "edit") {
                const course = myCoursesCache.find((c) => c.id === id);
                if (!course) {
                    return;
                }
                courseModalLabel.textContent = "Edit Course";
                courseIdInput.value = String(course.id);
                courseCodeInput.value = course.code;
                courseTitleInput.value = course.title;
                courseDescriptionInput.value = course.description || "";
                courseCreditInput.value = String(course.credit);
                coursePublishedInput.checked = Boolean(course.published);
                courseModal.show();
            } else if (action === "toggle-publish") {
                const publishFlag = btn.dataset.published === "true";
                await EduCoreApi.apiFetch(`/api/courses/${id}/publish?published=${publishFlag}`, { method: "PATCH" });
                EduCoreApi.showToast(publishFlag ? "Course published." : "Course unpublished.", "success");
                await refreshAll();
            } else if (action === "delete") {
                if (!window.confirm("Delete this course? This action cannot be undone.")) {
                    return;
                }
                await EduCoreApi.apiFetch(`/api/courses/${id}`, { method: "DELETE" });
                EduCoreApi.showToast("Course deleted.", "info");
                await refreshAll();
            }
        } catch (_err) {
            // Toast already shown by EduCoreApi.apiFetch
        }
    });

    async function refreshAll() {
        await loadMyCourses();
        await loadCatalog();
    }

    refreshAll();
})();
