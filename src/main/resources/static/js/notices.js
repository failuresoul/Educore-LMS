(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("notices.html");

    const api = EduCoreApi;
    const esc = api.escapeHtml;

    const user = api.getStoredUser();
    const isAdmin = api.hasRole(user, "ADMIN");
    const isTeacher = api.hasRole(user, "TEACHER");
    const canPost = isAdmin || isTeacher;

    const noticeList = document.getElementById("noticeList");
    const noticeTabs = document.getElementById("noticeTabs");
    const toggleFormBtn = document.getElementById("toggleNoticeFormBtn");
    const formCollapseEl = document.getElementById("noticeFormCollapse");
    const noticeForm = document.getElementById("noticeForm");
    const audienceInput = document.getElementById("noticeAudienceInput");
    const priorityInput = document.getElementById("noticePriorityInput");
    const expiresAtInput = document.getElementById("noticeExpiresAtInput");
    const titleInput = document.getElementById("noticeTitleInput");
    const contentInput = document.getElementById("noticeContentInput");
    const pinnedInput = document.getElementById("noticePinnedInput");

    const PRIORITY_RANK = { URGENT: 0, IMPORTANT: 1, NORMAL: 2 };
    const PRIORITY_LABEL = { URGENT: "Urgent", IMPORTANT: "Important", NORMAL: "Normal" };

    let myCourseIds = new Set();
    let currentTab = "active";

    function sortNotices(notices) {
        return notices.slice().sort((a, b) => {
            if (a.pinned !== b.pinned) {
                return a.pinned ? -1 : 1;
            }
            if (a.pinned && b.pinned && a.priority !== b.priority) {
                return (PRIORITY_RANK[a.priority] ?? 9) - (PRIORITY_RANK[b.priority] ?? 9);
            }
            return new Date(b.publishedAt || b.createdAt) - new Date(a.publishedAt || a.createdAt);
        });
    }

    function canModerate(notice) {
        // Mirrors the server: author or admin may delete; course teacher may also pin
        const isAuthor = user && notice.authorId === user.id;
        return {
            pin: isAdmin || isAuthor || (isTeacher && notice.courseId && myCourseIds.has(notice.courseId)),
            remove: isAdmin || isAuthor
        };
    }

    function renderNotice(n, options) {
        const archived = Boolean(options && options.archived);
        const perms = canModerate(n);
        const audience = n.courseId
            ? `<span class="badge bg-light text-dark border"><i class="bi bi-journal-bookmark me-1"></i>${esc(n.courseTitle || "Course")}</span>`
            : `<span class="badge bg-light text-dark border"><i class="bi bi-globe me-1"></i>All users</span>`;

        const expiredBadge = archived
            ? `<span class="badge bg-secondary"><i class="bi bi-clock-history me-1"></i>Expired</span>`
            : "";

        const actions = perms.pin || perms.remove
            ? `<div class="d-flex gap-2 ms-auto">
                   ${perms.pin ? `<button type="button" class="btn btn-outline-secondary btn-sm" data-action="pin" data-id="${n.id}" data-pinned="${n.pinned}">
                       <i class="bi ${n.pinned ? "bi-pin-angle" : "bi-pin-angle-fill"} me-1"></i>${n.pinned ? "Unpin" : "Pin"}</button>` : ""}
                   ${perms.remove ? `<button type="button" class="btn btn-outline-danger btn-sm" data-action="delete" data-id="${n.id}">
                       <i class="bi bi-trash"></i></button>` : ""}
               </div>`
            : "";

        return `
            <article class="panel-card p-3 p-md-4 ${!archived && n.pinned ? "notice-pinned" : ""}">
                <div class="d-flex flex-wrap align-items-center gap-2 mb-2">
                    ${n.pinned ? `<span class="badge bg-primary"><i class="bi bi-pin-angle-fill me-1"></i>Pinned</span>` : ""}
                    <span class="badge priority-badge-${esc(n.priority)}">${esc(PRIORITY_LABEL[n.priority] || n.priority)}</span>
                    ${expiredBadge}
                    ${audience}
                    ${actions}
                </div>
                <h5 class="fw-bold mb-2">${esc(n.title)}</h5>
                <p class="mb-2 text-prewrap">${esc(n.content)}</p>
                <div class="small text-muted">
                    ${esc(n.authorName || "Unknown")} &bull; ${esc(new Date(n.publishedAt || n.createdAt).toLocaleString())}
                    ${n.expiresAt ? ` &bull; ${archived ? "Expired" : "Expires"} ${esc(new Date(n.expiresAt).toLocaleString())}` : ""}
                </div>
            </article>
        `;
    }

    async function loadNotices() {
        const isArchived = currentTab === "archived" && canPost;
        const endpoint = isArchived ? "/api/notices/archived" : "/api/notices";
        try {
            const notices = (await api.apiFetch(endpoint)) || [];
            if (!notices.length) {
                noticeList.innerHTML = `<div class="panel-card p-4 text-center text-muted">${isArchived ? "No archived notices." : "No notices right now."}</div>`;
                return;
            }
            const ordered = isArchived
                ? notices.slice().sort((a, b) => new Date(b.publishedAt || b.createdAt) - new Date(a.publishedAt || a.createdAt))
                : sortNotices(notices);
            noticeList.innerHTML = ordered.map((n) => renderNotice(n, { archived: isArchived })).join("");
        } catch (_err) {
            noticeList.innerHTML = `<div class="panel-card p-4 text-center text-danger">Failed to load notices.</div>`;
        }
    }

    function setUpTabs() {
        if (!canPost || !noticeTabs) {
            return;
        }
        noticeTabs.classList.remove("d-none");
        noticeTabs.addEventListener("click", (e) => {
            const btn = e.target.closest("button[data-tab]");
            if (!btn) {
                return;
            }
            const nextTab = btn.dataset.tab;
            if (nextTab === currentTab) {
                return;
            }
            currentTab = nextTab;
            noticeTabs.querySelectorAll("button[data-tab]").forEach((tabBtn) => {
                const active = tabBtn.dataset.tab === currentTab;
                tabBtn.classList.toggle("active", active);
                tabBtn.setAttribute("aria-selected", active ? "true" : "false");
            });
            loadNotices();
        });
    }

    async function setUpForm() {
        if (!canPost) {
            return;
        }
        const courses = await EduCoreCourses.loadMyCourses();
        // Teachers may only post to their own courses; admins may post to any course or to everyone
        const postable = isAdmin ? courses : courses.filter((c) => user && c.teacherId === user.id);
        myCourseIds = new Set(postable.map((c) => c.id));

        const options = [];
        if (isAdmin) {
            options.push(`<option value="GLOBAL">All users (system-wide)</option>`);
        }
        postable.forEach((c) => {
            options.push(`<option value="${c.id}">${esc(c.code)} — ${esc(c.title)}</option>`);
        });

        if (!options.length) {
            return;
        }
        audienceInput.innerHTML = options.join("");
        toggleFormBtn.classList.remove("d-none");
    }

    noticeForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!noticeForm.checkValidity()) {
            noticeForm.classList.add("was-validated");
            return;
        }
        const audience = audienceInput.value;
        const payload = {
            title: titleInput.value.trim(),
            content: contentInput.value.trim(),
            priority: priorityInput.value,
            pinned: pinnedInput.checked,
            expiresAt: expiresAtInput.value ? new Date(expiresAtInput.value).toISOString() : null
        };
        if (payload.expiresAt && new Date(payload.expiresAt) <= new Date()) {
            api.showToast("The expiry time must be in the future.", "warning");
            return;
        }

        const url = audience === "GLOBAL" ? "/api/notices" : `/api/courses/${audience}/notices`;
        const submitBtn = noticeForm.querySelector('button[type="submit"]');
        submitBtn.disabled = true;
        try {
            await api.apiFetch(url, { method: "POST", body: payload });
            api.showToast("Notice published.", "success");
            noticeForm.reset();
            noticeForm.classList.remove("was-validated");
            bootstrap.Collapse.getOrCreateInstance(formCollapseEl).hide();
            await loadNotices();
        } catch (_err) {
            // Toast shown by apiFetch
        } finally {
            submitBtn.disabled = false;
        }
    });

    noticeList.addEventListener("click", async (e) => {
        const btn = e.target.closest("button[data-action]");
        if (!btn) {
            return;
        }
        const id = Number(btn.dataset.id);
        try {
            if (btn.dataset.action === "pin") {
                const pinned = btn.dataset.pinned !== "true";
                await api.apiFetch(`/api/notices/${id}/pin?pinned=${pinned}`, { method: "PATCH" });
                api.showToast(pinned ? "Notice pinned." : "Notice unpinned.", "success");
            } else if (btn.dataset.action === "delete") {
                if (!window.confirm("Delete this notice?")) {
                    return;
                }
                await api.apiFetch(`/api/notices/${id}`, { method: "DELETE" });
                api.showToast("Notice deleted.", "info");
            }
            await loadNotices();
        } catch (_err) {
            // Toast shown by apiFetch
        }
    });

    async function init() {
        setUpTabs();
        await setUpForm();
        await loadNotices();
    }

    init();
})();
