(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("forum.html");

    const api = EduCoreApi;
    const esc = api.escapeHtml;

    const user = api.getStoredUser();
    const userId = user ? user.id : null;
    const isAdmin = api.hasRole(user, "ADMIN");

    const threadId = Number(new URLSearchParams(window.location.search).get("id")) || null;

    const threadView = document.getElementById("threadView");
    const repliesHeading = document.getElementById("repliesHeading");
    const postList = document.getElementById("postList");
    const replySection = document.getElementById("replySection");
    const lockedNotice = document.getElementById("lockedNotice");
    const replyForm = document.getElementById("replyForm");
    const replyBodyInput = document.getElementById("replyBodyInput");
    const backLink = document.getElementById("backToForum");

    let thread = null;
    let courseTeacherId = null;

    const isThreadAuthor = () => thread && thread.authorId === userId;
    const isModerator = () => isAdmin || (courseTeacherId !== null && courseTeacherId === userId);
    // Server rule: only the thread author or the course teacher may accept an answer
    const canAccept = () => thread && thread.type === "QUESTION" && (isThreadAuthor() || courseTeacherId === userId);

    function formatTime(iso) {
        return iso ? new Date(iso).toLocaleString() : "";
    }

    function roleTags(authorId) {
        const tags = [];
        if (courseTeacherId !== null && authorId === courseTeacherId) {
            tags.push(`<span class="badge role-badge-TEACHER">Teacher</span>`);
        }
        if (thread && authorId === thread.authorId) {
            tags.push(`<span class="badge bg-light text-dark border">Author</span>`);
        }
        return tags.join(" ");
    }

    function renderThread() {
        document.title = `${thread.title} — EduCore LMS`;
        backLink.href = `/forum.html?courseId=${thread.courseId}`;

        const statusBadge = thread.type === "QUESTION"
            ? (thread.resolved
                ? `<span class="badge bg-success"><i class="bi bi-check2-circle me-1"></i>Resolved</span>`
                : `<span class="badge bg-warning-subtle text-warning">Unresolved</span>`)
            : `<span class="badge bg-light text-dark border">Discussion</span>`;
        const accepted = thread.posts.find((p) => p.acceptedAnswer);

        const canDelete = isThreadAuthor() || isModerator();
        const actions = [];
        if (isModerator()) {
            actions.push(`<button type="button" class="btn btn-outline-secondary btn-sm" data-action="lock">
                <i class="bi ${thread.locked ? "bi-unlock" : "bi-lock"} me-1"></i>${thread.locked ? "Unlock" : "Lock"}</button>`);
        }
        if (canDelete) {
            actions.push(`<button type="button" class="btn btn-outline-danger btn-sm" data-action="delete-thread">
                <i class="bi bi-trash me-1"></i>Delete</button>`);
        }

        threadView.innerHTML = `
            <article class="panel-card p-3 p-md-4">
                <div class="d-flex flex-wrap align-items-center gap-2 mb-2">
                    ${statusBadge}
                    ${thread.locked ? `<span class="badge bg-secondary"><i class="bi bi-lock-fill me-1"></i>Locked</span>` : ""}
                    <span class="badge bg-light text-dark border">${esc(thread.courseTitle || "Course")}</span>
                    ${actions.length ? `<div class="d-flex gap-2 ms-auto">${actions.join("")}</div>` : ""}
                </div>
                <h3 class="fw-bold mb-2">${esc(thread.title)}</h3>
                <div class="small text-muted mb-3">
                    ${esc(thread.authorName)} ${roleTags(thread.authorId)} &bull; ${esc(formatTime(thread.createdAt))}
                </div>
                <div class="text-prewrap">${esc(thread.body)}</div>
                ${accepted ? `
                    <div class="alert alert-success small mt-3 mb-0">
                        <i class="bi bi-check2-circle me-1"></i>This question has an accepted answer from
                        <strong>${esc(accepted.authorName)}</strong>. <a href="#post-${accepted.id}" class="alert-link">Jump to it</a>
                    </div>` : ""}
            </article>
        `;
    }

    function renderPost(post) {
        const canEdit = post.authorId === userId || isModerator();
        const acceptBtn = canAccept() && !post.acceptedAnswer
            ? `<button type="button" class="btn btn-outline-success btn-sm" data-action="accept" data-id="${post.id}">
                   <i class="bi bi-check2 me-1"></i>Accept answer</button>`
            : "";
        return `
            <article class="panel-card p-3 p-md-4 ${post.acceptedAnswer ? "post-accepted" : ""}" id="post-${post.id}">
                <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
                    <div class="small">
                        <strong>${esc(post.authorName)}</strong> ${roleTags(post.authorId)}
                        <span class="text-muted">&bull; ${esc(formatTime(post.createdAt))}</span>
                        ${post.editedAt ? `<span class="text-muted fst-italic">&bull; edited</span>` : ""}
                    </div>
                    ${post.acceptedAnswer ? `<span class="badge bg-success"><i class="bi bi-patch-check-fill me-1"></i>Accepted answer</span>` : ""}
                </div>
                <div class="post-body text-prewrap">${esc(post.body)}</div>
                ${acceptBtn || canEdit ? `
                    <div class="d-flex flex-wrap gap-2 mt-3 post-actions">
                        ${acceptBtn}
                        ${canEdit ? `
                            <button type="button" class="btn btn-link btn-sm p-0" data-action="edit-post" data-id="${post.id}">Edit</button>
                            <button type="button" class="btn btn-link btn-sm p-0 text-danger" data-action="delete-post" data-id="${post.id}">Delete</button>` : ""}
                    </div>` : ""}
            </article>
        `;
    }

    function renderPosts() {
        const count = thread.posts.length;
        repliesHeading.textContent = `${count} repl${count === 1 ? "y" : "ies"}`;
        repliesHeading.classList.remove("d-none");
        postList.innerHTML = count
            ? thread.posts.map(renderPost).join("")
            : `<div class="panel-card p-4 text-center text-muted">No replies yet. Be the first to answer.</div>`;

        replySection.classList.remove("d-none");
        lockedNotice.classList.toggle("d-none", !thread.locked);
        replyForm.classList.toggle("d-none", thread.locked);
    }

    async function loadThread() {
        try {
            thread = await api.apiFetch(`/api/threads/${threadId}`, { suppressToast: true });
        } catch (err) {
            threadView.innerHTML = `<div class="panel-card p-4 text-center text-danger">${esc(err.status === 403
                ? "You do not have access to this course forum."
                : err.status === 404 ? "This thread no longer exists." : "Failed to load the thread.")}</div>`;
            return;
        }
        if (courseTeacherId === null) {
            try {
                const course = await api.apiFetch(`/api/courses/${thread.courseId}`, { suppressToast: true });
                courseTeacherId = course ? course.teacherId : null;
            } catch (_err) {
                courseTeacherId = null;
            }
        }
        renderThread();
        renderPosts();
    }

    replyForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const body = replyBodyInput.value.trim();
        if (!body) {
            replyForm.classList.add("was-validated");
            return;
        }
        const submitBtn = replyForm.querySelector('button[type="submit"]');
        submitBtn.disabled = true;
        try {
            const post = await api.apiFetch(`/api/threads/${threadId}/posts`, { method: "POST", body: { body } });
            replyBodyInput.value = "";
            replyForm.classList.remove("was-validated");
            await loadThread();
            const el = document.getElementById(`post-${post.id}`);
            if (el) {
                el.scrollIntoView({ behavior: "smooth", block: "center" });
            }
        } catch (_err) {
            // Toast shown by apiFetch (e.g. 409 when the thread was just locked)
            await loadThread();
        } finally {
            submitBtn.disabled = false;
        }
    });

    function startInlineEdit(postId) {
        const article = document.getElementById(`post-${postId}`);
        const post = thread.posts.find((p) => p.id === postId);
        if (!article || !post || article.querySelector(".post-edit-form")) {
            return;
        }
        const bodyEl = article.querySelector(".post-body");
        const actionsEl = article.querySelector(".post-actions");
        bodyEl.classList.add("d-none");
        if (actionsEl) {
            actionsEl.classList.add("d-none");
        }
        bodyEl.insertAdjacentHTML("afterend", `
            <form class="post-edit-form">
                <textarea class="form-control mb-2" rows="4" maxlength="20000" required>${esc(post.body)}</textarea>
                <div class="d-flex gap-2 justify-content-end">
                    <button type="button" class="btn btn-outline-secondary btn-sm" data-action="cancel-edit">Cancel</button>
                    <button type="submit" class="btn btn-primary btn-sm">Save</button>
                </div>
            </form>
        `);
        const form = article.querySelector(".post-edit-form");
        form.querySelector("textarea").focus();
        form.addEventListener("submit", async (e) => {
            e.preventDefault();
            const body = form.querySelector("textarea").value.trim();
            if (!body) {
                return;
            }
            try {
                await api.apiFetch(`/api/posts/${postId}`, { method: "PUT", body: { body } });
                api.showToast("Reply updated.", "success");
                await loadThread();
            } catch (_err) {
                // Toast shown by apiFetch
            }
        });
    }

    document.addEventListener("click", async (e) => {
        const btn = e.target.closest("button[data-action]");
        if (!btn || !thread) {
            return;
        }
        const action = btn.dataset.action;
        const id = Number(btn.dataset.id);
        try {
            if (action === "accept") {
                btn.disabled = true;
                await api.apiFetch(`/api/posts/${id}/accept`, { method: "PATCH" });
                api.showToast("Answer accepted. The question is now resolved.", "success");
                await loadThread();
            } else if (action === "edit-post") {
                startInlineEdit(id);
            } else if (action === "cancel-edit") {
                renderPosts();
            } else if (action === "delete-post") {
                if (!window.confirm("Delete this reply?")) {
                    return;
                }
                await api.apiFetch(`/api/posts/${id}`, { method: "DELETE" });
                api.showToast("Reply deleted.", "info");
                await loadThread();
            } else if (action === "lock") {
                await api.apiFetch(`/api/threads/${threadId}/lock?locked=${!thread.locked}`, { method: "PATCH" });
                api.showToast(thread.locked ? "Thread unlocked." : "Thread locked.", "success");
                await loadThread();
            } else if (action === "delete-thread") {
                if (!window.confirm("Delete this thread and all of its replies?")) {
                    return;
                }
                await api.apiFetch(`/api/threads/${threadId}`, { method: "DELETE" });
                window.location.href = `/forum.html?courseId=${thread.courseId}`;
            }
        } catch (_err) {
            btn.disabled = false;
            // Toast shown by apiFetch
        }
    });

    if (threadId) {
        loadThread();
    } else {
        threadView.innerHTML = `<div class="panel-card p-4 text-center text-muted">No thread selected. <a href="/forum.html">Go to the forum</a>.</div>`;
    }
})();
