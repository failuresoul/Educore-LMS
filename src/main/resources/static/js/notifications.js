(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("notifications.html");

    const api = EduCoreApi;
    const esc = api.escapeHtml;
    const PAGE_SIZE = 10;

    const list = document.getElementById("notificationList");
    const subtitle = document.getElementById("notificationsSubtitle");
    const markAllBtn = document.getElementById("markAllReadBtn");
    const pager = document.getElementById("notificationPager");
    const pageInfo = document.getElementById("pageInfo");
    const prevBtn = document.getElementById("prevPageBtn");
    const nextBtn = document.getElementById("nextPageBtn");

    // The page number lives in the URL (1-based), so Back from an opened link returns to the same page.
    let currentPage = Math.max(0, (Number(new URLSearchParams(location.search).get("page")) || 1) - 1);
    let totalPages = 1;
    let unreadCount = 0;
    let loading = false;

    function syncUrl() {
        const url = new URL(location.href);
        if (currentPage > 0) {
            url.searchParams.set("page", String(currentPage + 1));
        } else {
            url.searchParams.delete("page");
        }
        history.replaceState(null, "", url);
    }

    function setUnreadCount(count) {
        unreadCount = Math.max(0, count);
        markAllBtn.disabled = unreadCount === 0;
        subtitle.textContent = unreadCount > 0
            ? `You have ${unreadCount} unread notification${unreadCount === 1 ? "" : "s"}.`
            : "You're all caught up.";
    }

    async function loadUnreadCount() {
        try {
            const data = await api.apiFetch("/api/notifications/me/unread-count", { suppressToast: true });
            setUnreadCount(data ? data.count : 0);
        } catch (_err) {
            // The list still works without the count.
        }
    }

    function absoluteTime(iso) {
        return iso ? new Date(iso).toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short" }) : "";
    }

    function renderRow(n) {
        const look = api.notificationIcon(n.link);
        const target = api.resolveNotificationLink(n.link) || "";
        return `
            <button type="button" class="notif-row ${n.read ? "" : "notif-unread"}"
                    data-id="${esc(n.id)}" data-read="${n.read}" data-link="${esc(target)}">
                <span class="icon-chip icon-chip-sm ${look.chip}"><i class="bi ${look.icon}"></i></span>
                <span class="flex-grow-1 min-w-0">
                    <span class="d-flex justify-content-between align-items-baseline gap-2">
                        <span class="notif-title notif-row-title">
                            ${n.read ? "" : `<span class="visually-hidden">Unread: </span>`}${esc(n.title)}
                        </span>
                        <time class="small text-muted text-nowrap" datetime="${esc(n.createdAt)}" title="${esc(absoluteTime(n.createdAt))}">
                            ${esc(api.formatRelativeTime(n.createdAt))}
                        </time>
                    </span>
                    <span class="d-block small notif-row-body mt-1">${esc(n.body)}</span>
                </span>
                ${target ? `<i class="bi bi-chevron-right notif-row-open" aria-hidden="true"></i>` : ""}
            </button>
        `;
    }

    function renderEmpty() {
        list.innerHTML = `
            <div class="empty-state">
                <i class="bi bi-bell-slash"></i>
                <div class="fw-semibold text-body">No notifications yet</div>
                <div class="small">Grades, notices, forum replies and new quizzes will show up here.</div>
            </div>
        `;
    }

    function renderPager(page) {
        const total = page.totalElements || 0;
        pager.classList.toggle("d-none", total === 0);
        if (total === 0) {
            return;
        }
        const from = currentPage * PAGE_SIZE + 1;
        const to = from + (page.content || []).length - 1;
        pageInfo.textContent = `Showing ${from}–${to} of ${total} · Page ${currentPage + 1} of ${totalPages}`;
        prevBtn.disabled = currentPage <= 0;
        nextBtn.disabled = currentPage + 1 >= totalPages;
    }

    async function loadPage() {
        if (loading) {
            return;
        }
        loading = true;
        prevBtn.disabled = true;
        nextBtn.disabled = true;
        list.setAttribute("aria-busy", "true");
        try {
            const page = await api.apiFetch(`/api/notifications/me?page=${currentPage}&size=${PAGE_SIZE}`);
            totalPages = Math.max(1, page.totalPages || 1);

            // A stale ?page= beyond the end: jump to the last page instead of showing nothing.
            if (!(page.content || []).length && currentPage > 0 && currentPage >= totalPages) {
                currentPage = totalPages - 1;
                loading = false;
                return loadPage();
            }

            const items = page.content || [];
            if (items.length) {
                list.innerHTML = items.map(renderRow).join("");
            } else {
                renderEmpty();
            }
            renderPager(page);
            syncUrl();
        } catch (_err) {
            list.innerHTML = `
                <div class="empty-state">
                    <i class="bi bi-exclamation-triangle"></i>
                    <div class="fw-semibold text-body">Could not load notifications</div>
                    <button type="button" class="btn btn-outline-primary btn-sm mt-3" id="retryBtn">
                        <i class="bi bi-arrow-clockwise me-1"></i>Try again
                    </button>
                </div>
            `;
            pager.classList.add("d-none");
        } finally {
            loading = false;
            list.removeAttribute("aria-busy");
        }
    }

    function markRowRead(row) {
        row.classList.remove("notif-unread");
        row.dataset.read = "true";
        const hidden = row.querySelector(".visually-hidden");
        if (hidden) {
            hidden.remove();
        }
    }

    list.addEventListener("click", async (e) => {
        if (e.target.closest("#retryBtn")) {
            loadPage();
            return;
        }
        const row = e.target.closest(".notif-row");
        if (!row) {
            return;
        }
        if (row.dataset.read !== "true") {
            try {
                await api.apiFetch(`/api/notifications/${row.dataset.id}/read`, { method: "PATCH", suppressToast: true });
                markRowRead(row);
                setUnreadCount(unreadCount - 1);
                api.refreshUnreadCount();
            } catch (_err) {
                // Opening the link matters more than the read flag; carry on.
            }
        }
        if (row.dataset.link) {
            window.location.href = row.dataset.link;
        }
    });

    markAllBtn.addEventListener("click", async () => {
        markAllBtn.disabled = true;
        try {
            await api.apiFetch("/api/notifications/me/read-all", { method: "PATCH" });
            list.querySelectorAll(".notif-row.notif-unread").forEach(markRowRead);
            setUnreadCount(0);
            api.refreshUnreadCount();
            api.showToast("All notifications marked as read.", "success");
        } catch (_err) {
            markAllBtn.disabled = unreadCount === 0;
        }
    });

    // "Mark all read" in the topbar bell dropdown: keep this page in step.
    document.addEventListener("educore:notifications-read-all", () => {
        list.querySelectorAll(".notif-row.notif-unread").forEach(markRowRead);
        setUnreadCount(0);
    });

    prevBtn.addEventListener("click", () => {
        if (currentPage > 0) {
            currentPage--;
            loadPage().then(() => window.scrollTo({ top: 0, behavior: "smooth" }));
        }
    });

    nextBtn.addEventListener("click", () => {
        if (currentPage + 1 < totalPages) {
            currentPage++;
            loadPage().then(() => window.scrollTo({ top: 0, behavior: "smooth" }));
        }
    });

    loadUnreadCount();
    loadPage();
})();
