(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("forum.html");

    const api = EduCoreApi;
    const esc = api.escapeHtml;
    const PAGE_SIZE = 15;

    const courseSelect = document.getElementById("courseSelect");
    const newThreadBtn = document.getElementById("newThreadBtn");
    const unresolvedOnlyInput = document.getElementById("unresolvedOnlyInput");
    const searchForm = document.getElementById("threadSearchForm");
    const searchInput = document.getElementById("threadSearchInput");
    const threadList = document.getElementById("threadList");
    const threadCount = document.getElementById("threadCount");
    const pagination = document.getElementById("threadPagination");

    const threadModal = new bootstrap.Modal(document.getElementById("threadModal"));
    const threadForm = document.getElementById("threadForm");
    const threadTitleInput = document.getElementById("threadTitleInput");
    const threadBodyInput = document.getElementById("threadBodyInput");

    const SEARCH_DEBOUNCE_MS = 300;

    let selectedCourseId = null;
    let currentPage = 0;
    let latestRequest = 0;
    let searchTimer = null;

    const initialParams = new URLSearchParams(window.location.search);
    unresolvedOnlyInput.checked = initialParams.get("unresolved") === "true";
    searchInput.value = initialParams.get("search") || "";

    function searchTerm() {
        return searchInput.value.trim();
    }

    /** Keeps the filters in the URL so a reload or shared link shows the same list. */
    function syncUrl() {
        const url = new URL(window.location.href);
        if (unresolvedOnlyInput.checked) {
            url.searchParams.set("unresolved", "true");
        } else {
            url.searchParams.delete("unresolved");
        }
        if (searchTerm()) {
            url.searchParams.set("search", searchTerm());
        } else {
            url.searchParams.delete("search");
        }
        window.history.replaceState({}, "", url);
    }

    /** Escapes the title and wraps case-insensitive matches of the search term in <mark>. */
    function highlight(text, term) {
        const value = String(text ?? "");
        if (!term) {
            return esc(value);
        }
        const lower = value.toLowerCase();
        const needle = term.toLowerCase();
        let html = "";
        let from = 0;
        let at = lower.indexOf(needle);
        while (at !== -1) {
            html += esc(value.slice(from, at)) + `<mark class="search-hit">${esc(value.slice(at, at + needle.length))}</mark>`;
            from = at + needle.length;
            at = lower.indexOf(needle, from);
        }
        return html + esc(value.slice(from));
    }

    function timeAgo(iso) {
        if (!iso) {
            return "";
        }
        const minutes = Math.round((Date.now() - new Date(iso).getTime()) / 60000);
        if (minutes < 1) {
            return "just now";
        }
        if (minutes < 60) {
            return `${minutes}m ago`;
        }
        const hours = Math.round(minutes / 60);
        if (hours < 24) {
            return `${hours}h ago`;
        }
        const days = Math.round(hours / 24);
        return days < 30 ? `${days}d ago` : new Date(iso).toLocaleDateString();
    }

    function threadBadges(t) {
        const badges = [];
        if (t.type === "QUESTION") {
            badges.push(t.resolved
                ? `<span class="badge bg-success"><i class="bi bi-check2-circle me-1"></i>Resolved</span>`
                : `<span class="badge bg-warning-subtle text-warning">Unresolved</span>`);
        } else {
            badges.push(`<span class="badge bg-light text-dark border">Discussion</span>`);
        }
        if (t.locked) {
            badges.push(`<span class="badge bg-secondary"><i class="bi bi-lock-fill me-1"></i>Locked</span>`);
        }
        return badges.join(" ");
    }

    function renderThreadRow(t, term) {
        const icon = t.type === "QUESTION" ? "bi-question-circle" : "bi-chat-dots";
        return `
            <a href="/thread.html?id=${t.id}" class="list-group-item list-group-item-action thread-row py-3">
                <div class="d-flex gap-3 align-items-start">
                    <i class="bi ${icon} fs-4 text-primary"></i>
                    <div class="flex-grow-1" style="min-width: 0;">
                        <div class="d-flex flex-wrap align-items-center gap-2 mb-1">
                            <span class="fw-semibold">${highlight(t.title, term)}</span>
                            ${threadBadges(t)}
                        </div>
                        <div class="small text-muted">
                            Started by ${esc(t.authorName)} &bull; ${esc(timeAgo(t.createdAt))}
                        </div>
                    </div>
                    <div class="text-end small text-muted text-nowrap">
                        <div><i class="bi bi-reply me-1"></i>${t.replyCount} repl${t.replyCount === 1 ? "y" : "ies"}</div>
                        <div>active ${esc(timeAgo(t.lastActivityAt))}</div>
                    </div>
                </div>
            </a>
        `;
    }

    function renderPagination(totalPages) {
        if (totalPages <= 1) {
            pagination.innerHTML = "";
            return;
        }
        const item = (page, label, disabled, active) => `
            <li class="page-item ${disabled ? "disabled" : ""} ${active ? "active" : ""}">
                <button type="button" class="page-link" data-page="${page}" ${disabled ? "tabindex=\"-1\"" : ""}>${label}</button>
            </li>`;
        const items = [item(currentPage - 1, "&laquo;", currentPage === 0, false)];
        for (let p = 0; p < totalPages; p++) {
            items.push(item(p, String(p + 1), false, p === currentPage));
        }
        items.push(item(currentPage + 1, "&raquo;", currentPage >= totalPages - 1, false));
        pagination.innerHTML = items.join("");
    }

    async function loadThreads() {
        if (!selectedCourseId) {
            threadList.innerHTML = `<div class="list-group-item p-4 text-center text-muted">You are not part of any course yet.</div>`;
            return;
        }
        threadList.innerHTML = `<div class="list-group-item p-4 text-center text-muted">Loading threads...</div>`;
        const unresolved = unresolvedOnlyInput.checked;
        const term = searchTerm();
        const params = new URLSearchParams({ page: String(currentPage), size: String(PAGE_SIZE), unresolved: String(unresolved) });
        if (term) {
            params.set("search", term);
        }
        // Typing fires several requests; only the newest one may update the list.
        const requestId = ++latestRequest;
        try {
            const page = await api.apiFetch(`/api/courses/${selectedCourseId}/threads?${params}`);
            if (requestId !== latestRequest) {
                return;
            }
            const threads = (page && page.content) || [];
            const totalPages = page.totalPages ?? (page.page && page.page.totalPages) ?? 1;
            const totalElements = page.totalElements ?? (page.page && page.page.totalElements) ?? threads.length;

            threadCount.textContent = `${totalElements} thread${totalElements === 1 ? "" : "s"}${term ? " found" : ""}`;
            let emptyMessage;
            if (term) {
                emptyMessage = `No ${unresolved ? "unresolved " : ""}threads match &ldquo;${esc(term)}&rdquo;.
                    <div class="mt-2"><button type="button" class="btn btn-outline-secondary btn-sm" id="clearSearchBtn">
                        <i class="bi bi-x-lg me-1"></i>Clear search</button></div>`;
            } else {
                emptyMessage = unresolved
                    ? "No unresolved questions. Nice!"
                    : "No threads yet. Start the conversation with <strong>New Thread</strong>.";
            }
            threadList.innerHTML = threads.length
                ? threads.map((t) => renderThreadRow(t, term)).join("")
                : `<div class="list-group-item p-4 text-center text-muted">${emptyMessage}</div>`;
            renderPagination(totalPages);
        } catch (err) {
            if (requestId !== latestRequest) {
                return;
            }
            threadCount.textContent = "";
            pagination.innerHTML = "";
            threadList.innerHTML = `<div class="list-group-item p-4 text-center text-danger">${esc(err.status === 403
                ? "You do not have access to this course forum."
                : "Failed to load threads.")}</div>`;
        }
    }

    unresolvedOnlyInput.addEventListener("change", () => {
        currentPage = 0;
        syncUrl();
        loadThreads();
    });

    function runSearch() {
        clearTimeout(searchTimer);
        currentPage = 0;
        syncUrl();
        loadThreads();
    }

    // Search as you type (debounced); Enter searches immediately; Escape clears.
    searchInput.addEventListener("input", () => {
        clearTimeout(searchTimer);
        searchTimer = setTimeout(runSearch, SEARCH_DEBOUNCE_MS);
    });

    searchInput.addEventListener("keydown", (e) => {
        if (e.key === "Escape" && searchInput.value) {
            e.preventDefault();
            searchInput.value = "";
            runSearch();
        }
    });

    searchForm.addEventListener("submit", (e) => {
        e.preventDefault();
        runSearch();
    });

    threadList.addEventListener("click", (e) => {
        if (e.target.closest("#clearSearchBtn")) {
            searchInput.value = "";
            runSearch();
            searchInput.focus();
        }
    });

    pagination.addEventListener("click", (e) => {
        const btn = e.target.closest("button[data-page]");
        if (!btn || btn.closest(".disabled")) {
            return;
        }
        currentPage = Number(btn.dataset.page);
        loadThreads();
        window.scrollTo({ top: 0, behavior: "smooth" });
    });

    newThreadBtn.addEventListener("click", () => {
        threadForm.reset();
        threadForm.classList.remove("was-validated");
        threadModal.show();
    });

    threadForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!threadForm.checkValidity()) {
            threadForm.classList.add("was-validated");
            return;
        }
        const payload = {
            title: threadTitleInput.value.trim(),
            body: threadBodyInput.value.trim(),
            type: threadForm.querySelector('input[name="threadType"]:checked').value
        };
        const submitBtn = threadForm.querySelector('button[type="submit"]');
        submitBtn.disabled = true;
        try {
            const thread = await api.apiFetch(`/api/courses/${selectedCourseId}/threads`, { method: "POST", body: payload });
            window.location.href = `/thread.html?id=${thread.id}`;
        } catch (_err) {
            submitBtn.disabled = false;
        }
    });

    async function init() {
        selectedCourseId = await EduCoreCourses.bindCourseSelect(courseSelect, (courseId) => {
            selectedCourseId = courseId;
            currentPage = 0;
            loadThreads();
        });
        newThreadBtn.disabled = !selectedCourseId;
        await loadThreads();
    }

    init();
})();
