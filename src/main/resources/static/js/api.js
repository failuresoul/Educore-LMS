(function (global) {
    "use strict";

    const TOKEN_KEY = "educore_token";
    const USER_KEY = "educore_user";

    function getToken() {
        return localStorage.getItem(TOKEN_KEY);
    }

    function getStoredUser() {
        const raw = localStorage.getItem(USER_KEY);
        if (!raw) {
            return null;
        }
        try {
            return JSON.parse(raw);
        } catch (_err) {
            return null;
        }
    }

    function setAuth(token, user) {
        if (token) {
            localStorage.setItem(TOKEN_KEY, token);
        }
        if (user) {
            localStorage.setItem(USER_KEY, JSON.stringify(user));
        }
    }

    function clearAuth() {
        localStorage.removeItem(TOKEN_KEY);
        localStorage.removeItem(USER_KEY);
    }

    function escapeHtml(value) {
        if (value === null || value === undefined) {
            return "";
        }
        return String(value)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    function ensureToastContainer() {
        let container = document.getElementById("educoreToastContainer");
        if (!container) {
            container = document.createElement("div");
            container.id = "educoreToastContainer";
            container.className = "toast-container toast-container-educore";
            document.body.appendChild(container);
        }
        return container;
    }

    function showToast(message, variant = "danger") {
        const container = ensureToastContainer();
        const bgClass = variant === "success"
            ? "text-bg-success"
            : variant === "warning"
                ? "text-bg-warning"
                : variant === "info"
                    ? "text-bg-info"
                    : "text-bg-danger";

        const toastEl = document.createElement("div");
        toastEl.className = `toast align-items-center ${bgClass} border-0`;
        toastEl.setAttribute("role", "alert");
        toastEl.setAttribute("aria-live", "assertive");
        toastEl.setAttribute("aria-atomic", "true");
        toastEl.innerHTML = `
            <div class="d-flex">
                <div class="toast-body">${escapeHtml(message)}</div>
                <button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast" aria-label="Close"></button>
            </div>
        `;
        container.appendChild(toastEl);

        if (global.bootstrap && global.bootstrap.Toast) {
            const toast = new global.bootstrap.Toast(toastEl, { delay: 4500 });
            toast.show();
            toastEl.addEventListener("hidden.bs.toast", () => toastEl.remove());
        } else {
            setTimeout(() => toastEl.remove(), 4500);
        }
    }

    async function apiFetch(url, options = {}) {
        const {
            method = "GET",
            body,
            headers = {},
            skipAuth = false,
            suppressToast = false
        } = options;

        const finalHeaders = {
            Accept: "application/json",
            ...headers
        };

        if (body !== undefined && !(body instanceof FormData) && !finalHeaders["Content-Type"]) {
            finalHeaders["Content-Type"] = "application/json";
        }

        if (!skipAuth) {
            const token = getToken();
            if (token) {
                finalHeaders.Authorization = `Bearer ${token}`;
            }
        }

        const response = await fetch(url, {
            method,
            headers: finalHeaders,
            body: body !== undefined && !(body instanceof FormData) && typeof body !== "string"
                ? JSON.stringify(body)
                : body
        });

        if (response.status === 401) {
            const isLoginRequest = url.includes("/api/auth/login");
            let errorData = null;
            try {
                errorData = await response.json();
            } catch (_err) {
                errorData = null;
            }
            const message = (errorData && errorData.message) || "Session expired. Please log in again.";

            if (!isLoginRequest) {
                clearAuth();
                if (!window.location.pathname.endsWith("/login.html")) {
                    window.location.href = "/login.html";
                }
            } else if (!suppressToast) {
                showToast(message, "danger");
            }
            const err = new Error(message);
            err.status = 401;
            err.apiError = errorData;
            throw err;
        }

        if (response.status === 204) {
            return null;
        }

        const contentType = response.headers.get("Content-Type") || "";
        const data = contentType.includes("application/json")
            ? await response.json()
            : await response.text();

        if (!response.ok) {
            let message = "Request failed";
            if (data && typeof data === "object") {
                message = data.message || message;
                if (data.fieldErrors && Object.keys(data.fieldErrors).length > 0) {
                    const details = Object.entries(data.fieldErrors)
                        .map(([field, msg]) => `${field}: ${msg}`)
                        .join(" | ");
                    message = `${message} (${details})`;
                }
            } else if (typeof data === "string" && data.trim()) {
                message = data;
            }

            if (!suppressToast) {
                showToast(message, "danger");
            }

            const err = new Error(message);
            err.status = response.status;
            err.apiError = data;
            throw err;
        }

        return data;
    }

    /**
     * Downloads a file from a protected endpoint. A plain <a href> cannot send the JWT,
     * so the file is fetched with the Authorization header and saved from a blob.
     */
    async function downloadFile(url, fallbackName = "download") {
        const token = getToken();
        const response = await fetch(url, {
            headers: token ? { Authorization: `Bearer ${token}` } : {}
        });
        if (response.status === 401) {
            clearAuth();
            window.location.href = "/login.html";
            return;
        }
        if (!response.ok) {
            let message = "Download failed";
            try {
                const err = await response.json();
                message = err.message || message;
            } catch (_e) {
                // non-JSON error body
            }
            showToast(message, "danger");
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
        setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
    }

    function requireAuth() {
        if (!getToken()) {
            window.location.href = "/login.html";
            return false;
        }
        return true;
    }

    function hasRole(user, roleName) {
        return Boolean(user && Array.isArray(user.roles) && user.roles.includes(roleName));
    }

    // ---- App shell: sidebar navigation + topbar (bell, user menu) ----

    const HEAD_ASSETS = [
        "https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&display=swap",
        "https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.3/font/bootstrap-icons.min.css"
    ];

    /** Adds the Inter font and Bootstrap Icons stylesheets if a page did not include them. */
    function ensureHeadAssets() {
        HEAD_ASSETS.forEach((href) => {
            if (!document.querySelector(`link[href="${href}"]`)) {
                const link = document.createElement("link");
                link.rel = "stylesheet";
                link.href = href;
                document.head.appendChild(link);
            }
        });
    }

    function initialsOf(name) {
        const parts = String(name || "?").trim().split(/\s+/).filter(Boolean);
        const letters = parts.length > 1 ? parts[0][0] + parts[parts.length - 1][0] : (parts[0] || "?").slice(0, 2);
        return letters.toUpperCase();
    }

    /** Stable hue per name, so each person keeps the same avatar colour. */
    function hueOf(text) {
        let hash = 0;
        for (const ch of String(text || "")) {
            hash = (hash * 31 + ch.charCodeAt(0)) % 360;
        }
        return hash;
    }

    function avatarHtml(name, extraClass = "") {
        return `<span class="avatar ${extraClass}" style="--avatar-hue:${hueOf(name)}" aria-hidden="true">${escapeHtml(initialsOf(name))}</span>`;
    }

    function primaryRole(user) {
        if (hasRole(user, "ADMIN")) {
            return "ADMIN";
        }
        if (hasRole(user, "TEACHER")) {
            return "TEACHER";
        }
        return hasRole(user, "STUDENT") ? "STUDENT" : null;
    }

    const ROLE_LABEL = { ADMIN: "Administrator", TEACHER: "Teacher", STUDENT: "Student" };

    function navSections(user) {
        const isStudent = hasRole(user, "STUDENT");
        const sections = [
            {
                title: "Overview",
                items: [{ href: "/dashboard.html", label: "Dashboard", icon: "bi-grid-1x2" }]
            },
            {
                title: "Learning",
                items: [
                    { href: "/courses.html", label: "Courses", icon: "bi-journal-bookmark" },
                    { href: "/assignments.html", label: "Assignments", icon: "bi-file-earmark-text" },
                    { href: "/quizzes.html", label: "Quizzes", icon: "bi-ui-checks-grid" },
                    ...(isStudent ? [{ href: "/progress.html", label: "My Progress", icon: "bi-graph-up-arrow" }] : [])
                ]
            },
            {
                title: "Community",
                items: [
                    { href: "/notices.html", label: "Notices", icon: "bi-megaphone" },
                    { href: "/forum.html", label: "Forum", icon: "bi-chat-square-text" }
                ]
            }
        ];
        if (hasRole(user, "ADMIN")) {
            sections.push({
                title: "Administration",
                items: [{ href: "/admin-users.html", label: "Users", icon: "bi-people" }]
            });
        }
        return sections;
    }

    // Pages reached from another section keep that section highlighted
    const ACTIVE_ALIASES = {
        "course-detail.html": "courses.html",
        "grade-submissions.html": "assignments.html",
        "take-quiz.html": "quizzes.html",
        "thread.html": "forum.html"
    };

    function pageTitle() {
        return (document.title || "").split(" — ")[0].trim() || "EduCore";
    }

    function renderNavbar(activeFile) {
        const mount = document.getElementById("appNavbar");
        if (!mount) {
            return;
        }
        ensureHeadAssets();
        document.body.classList.add("app-shell");

        const user = getStoredUser();
        const name = user ? user.fullName || user.email : "Guest";
        const role = primaryRole(user);
        const active = ACTIVE_ALIASES[activeFile] || activeFile;
        const sections = navSections(user);

        // Pages outside the sidebar menu name their own breadcrumb section.
        let sectionLabel = { "notifications.html": "Account" }[active] || null;
        const navHtml = sections.map((section) => `
            <div class="sidebar-section">${section.title}</div>
            ${section.items.map((item) => {
                const isActive = Boolean(active) && item.href.endsWith(active);
                if (isActive) {
                    sectionLabel = section.title;
                }
                return `<a class="sidebar-link ${isActive ? "active" : ""}" href="${item.href}" ${isActive ? 'aria-current="page"' : ""}>
                            <i class="bi ${item.icon}"></i><span>${item.label}</span>
                        </a>`;
            }).join("")}
        `).join("");

        const userMenu = user ? `
            ${notificationBellHtml()}
            <div class="dropdown">
                <button type="button" class="user-menu-btn" data-bs-toggle="dropdown" aria-expanded="false" aria-label="Account menu">
                    ${avatarHtml(name)}
                    <span class="d-none d-md-inline text-start lh-sm">
                        <span class="d-block fw-semibold small text-truncate" style="max-width: 150px;">${escapeHtml(name)}</span>
                        ${role ? `<span class="d-block text-muted" style="font-size: 0.72rem;">${ROLE_LABEL[role]}</span>` : ""}
                    </span>
                    <i class="bi bi-chevron-down small text-muted d-none d-md-inline"></i>
                </button>
                <div class="dropdown-menu dropdown-menu-end" style="min-width: 240px;">
                    <div class="d-flex align-items-center gap-2 px-2 py-2 mb-1">
                        ${avatarHtml(name, "avatar-lg")}
                        <div class="lh-sm" style="min-width: 0;">
                            <div class="fw-semibold text-truncate">${escapeHtml(name)}</div>
                            <div class="small text-muted text-truncate">${escapeHtml(user.email || "")}</div>
                            ${role ? `<span class="badge role-badge-${role} mt-1">${ROLE_LABEL[role]}</span>` : ""}
                        </div>
                    </div>
                    <div class="dropdown-divider"></div>
                    <a class="dropdown-item" href="/dashboard.html"><i class="bi bi-grid-1x2 me-2 text-muted"></i>Dashboard</a>
                    <a class="dropdown-item" href="/courses.html"><i class="bi bi-journal-bookmark me-2 text-muted"></i>My courses</a>
                    ${hasRole(user, "STUDENT") ? `<a class="dropdown-item" href="/progress.html"><i class="bi bi-graph-up-arrow me-2 text-muted"></i>My progress</a>` : ""}
                    <div class="dropdown-divider"></div>
                    <button type="button" class="dropdown-item text-danger js-logout"><i class="bi bi-box-arrow-right me-2"></i>Sign out</button>
                </div>
            </div>
        ` : `
            <a href="/login.html" class="btn btn-outline-secondary btn-sm">Sign in</a>
            <a href="/register.html" class="btn btn-primary btn-sm">Get started</a>
        `;

        mount.innerHTML = `
            <aside class="offcanvas-lg offcanvas-start app-sidebar" tabindex="-1" id="appSidebar" aria-label="Main navigation">
                <div class="sidebar-inner">
                    <div class="d-flex align-items-center justify-content-between">
                        <a class="sidebar-brand" href="/dashboard.html">
                            <span class="brand-mark"><i class="bi bi-mortarboard-fill"></i></span>
                            <span>EduCore<span class="fw-normal" style="color:#818cf8"> LMS</span></span>
                        </a>
                        <button type="button" class="btn-close btn-close-white d-lg-none me-3" data-bs-dismiss="offcanvas"
                                data-bs-target="#appSidebar" aria-label="Close menu"></button>
                    </div>
                    <nav class="sidebar-nav">${navHtml}</nav>
                    ${user ? `
                        <div class="sidebar-footer">
                            <div class="sidebar-user">
                                ${avatarHtml(name)}
                                <div class="flex-grow-1" style="min-width: 0;">
                                    <div class="sidebar-user-name text-truncate">${escapeHtml(name)}</div>
                                    <div class="sidebar-user-role">${role ? ROLE_LABEL[role] : ""}</div>
                                </div>
                                <button type="button" class="sidebar-logout js-logout" title="Sign out" aria-label="Sign out">
                                    <i class="bi bi-box-arrow-right"></i>
                                </button>
                            </div>
                        </div>` : ""}
                </div>
            </aside>
            <header class="app-topbar">
                <button type="button" class="topbar-icon-btn d-lg-none" data-bs-toggle="offcanvas" data-bs-target="#appSidebar"
                        aria-controls="appSidebar" aria-label="Open menu">
                    <i class="bi bi-list"></i>
                </button>
                <div class="topbar-title flex-grow-1">
                    <div class="topbar-breadcrumb">EduCore${sectionLabel ? ` <i class="bi bi-chevron-right" style="font-size: 0.6rem;"></i> ${escapeHtml(sectionLabel)}` : ""}</div>
                    <div class="topbar-page" id="topbarPageTitle">${escapeHtml(pageTitle())}</div>
                </div>
                <div class="d-flex align-items-center gap-2">${userMenu}</div>
            </header>
        `;

        // Keep the topbar title in sync when a page renames itself (e.g. thread or quiz titles)
        const titleEl = document.querySelector("title");
        if (titleEl && global.MutationObserver) {
            new MutationObserver(() => {
                const el = document.getElementById("topbarPageTitle");
                if (el) {
                    el.textContent = pageTitle();
                }
            }).observe(titleEl, { childList: true, characterData: true, subtree: true });
        }

        mount.querySelectorAll(".js-logout").forEach((btn) => {
            btn.addEventListener("click", () => {
                if (global.EduCoreAuth && typeof global.EduCoreAuth.logout === "function") {
                    global.EduCoreAuth.logout();
                } else {
                    clearAuth();
                    window.location.href = "/login.html";
                }
            });
        });

        if (user) {
            initNotificationBell();
        }
    }

    // ---- Topbar notification bell (unread badge, latest 5, mark all read) ----

    const NOTIF_POLL_MS = 60000;
    let notifPollTimer = null;

    function notificationBellHtml() {
        return `
            <div class="dropdown" id="notifDropdown">
                <button type="button" id="notifBellBtn" class="topbar-icon-btn"
                        data-bs-toggle="dropdown" data-bs-auto-close="outside" aria-expanded="false" aria-label="Notifications">
                    <i class="bi bi-bell"></i>
                    <span id="notifBadge" class="notif-dot d-none">0</span>
                </button>
                <div class="dropdown-menu dropdown-menu-end notif-menu">
                    <div class="d-flex justify-content-between align-items-center px-3 py-3 border-bottom">
                        <div>
                            <div class="fw-semibold">Notifications</div>
                            <div class="small text-muted" id="notifSubtitle">Latest activity</div>
                        </div>
                        <button type="button" id="notifMarkAllBtn" class="btn btn-sm btn-outline-secondary">
                            <i class="bi bi-check2-all me-1"></i>Mark all read
                        </button>
                    </div>
                    <div id="notifList" class="notif-list">
                        <div class="px-3 py-4 small text-muted text-center">Loading...</div>
                    </div>
                    <a href="/notifications.html" class="notif-footer">
                        View all notifications <i class="bi bi-arrow-right ms-1"></i>
                    </a>
                </div>
            </div>
        `;
    }

    /** Icon + colour for a notification, based on where its link points. */
    function notificationIcon(link) {
        const value = link || "";
        if (value.startsWith("/threads/")) {
            return { icon: "bi-chat-square-text", chip: "chip-violet" };
        }
        if (value.endsWith("/notices")) {
            return { icon: "bi-megaphone", chip: "chip-amber" };
        }
        if (value === "/grades") {
            return { icon: "bi-award", chip: "chip-emerald" };
        }
        if (value === "/quizzes") {
            return { icon: "bi-ui-checks-grid", chip: "chip-cyan" };
        }
        if (value === "/assignments") {
            return { icon: "bi-file-earmark-text", chip: "chip-indigo" };
        }
        return { icon: "bi-bell", chip: "chip-slate" };
    }


    /** Maps backend notification links (e.g. "/threads/5", "/grades") to the static pages that show them. */
    function resolveNotificationLink(link) {
        if (!link) {
            return null;
        }
        const thread = link.match(/^\/threads\/(\d+)/);
        if (thread) {
            return `/thread.html?id=${thread[1]}`;
        }
        if (link.endsWith("/notices")) {
            return "/notices.html";
        }
        const routes = {
            "/quizzes": "/quizzes.html",
            "/assignments": "/assignments.html",
            "/grades": "/progress.html"
        };
        if (routes[link]) {
            return routes[link];
        }
        return link.endsWith(".html") || link.includes(".html?") ? link : null;
    }

    function formatRelativeTime(iso) {
        if (!iso) {
            return "";
        }
        const seconds = Math.round((Date.now() - new Date(iso).getTime()) / 1000);
        if (seconds < 60) {
            return "just now";
        }
        const minutes = Math.round(seconds / 60);
        if (minutes < 60) {
            return `${minutes}m ago`;
        }
        const hours = Math.round(minutes / 60);
        if (hours < 24) {
            return `${hours}h ago`;
        }
        const days = Math.round(hours / 24);
        return days < 7 ? `${days}d ago` : new Date(iso).toLocaleDateString();
    }

    function setUnreadBadge(count) {
        const badge = document.getElementById("notifBadge");
        if (!badge) {
            return;
        }
        if (count > 0) {
            badge.textContent = count > 99 ? "99+" : String(count);
            badge.classList.remove("d-none");
        } else {
            badge.classList.add("d-none");
        }
    }

    async function refreshUnreadCount() {
        try {
            const data = await apiFetch("/api/notifications/me/unread-count", { suppressToast: true });
            setUnreadBadge(data ? data.count : 0);
        } catch (_err) {
            // Background refresh: stay quiet; the next poll will retry
        }
    }

    async function loadLatestNotifications() {
        const list = document.getElementById("notifList");
        if (!list) {
            return;
        }
        try {
            const page = await apiFetch("/api/notifications/me?page=0&size=5", { suppressToast: true });
            const items = (page && page.content) || [];
            if (!items.length) {
                list.innerHTML = `
                    <div class="empty-state py-4">
                        <i class="bi bi-bell-slash"></i>
                        <div class="fw-semibold text-body">You're all caught up</div>
                        <div class="small">New activity will show up here.</div>
                    </div>`;
                return;
            }
            list.innerHTML = items.map((n) => {
                const look = notificationIcon(n.link);
                return `
                    <button type="button" class="dropdown-item notif-item ${n.read ? "" : "notif-unread"}"
                            data-notif-id="${n.id}" data-notif-read="${n.read}"
                            data-notif-link="${escapeHtml(resolveNotificationLink(n.link) || "")}">
                        <span class="icon-chip icon-chip-sm ${look.chip}"><i class="bi ${look.icon}"></i></span>
                        <span class="flex-grow-1" style="min-width: 0;">
                            <span class="d-flex justify-content-between gap-2">
                                <span class="fw-semibold text-truncate notif-title">${escapeHtml(n.title)}</span>
                                <span class="text-muted small text-nowrap">${escapeHtml(formatRelativeTime(n.createdAt))}</span>
                            </span>
                            <span class="d-block small text-muted notif-body">${escapeHtml(n.body)}</span>
                        </span>
                    </button>
                `;
            }).join("");
        } catch (_err) {
            list.innerHTML = `<div class="px-3 py-4 small text-danger text-center">Could not load notifications.</div>`;
        }
    }

    function initNotificationBell() {
        const dropdown = document.getElementById("notifDropdown");
        if (!dropdown) {
            return;
        }

        dropdown.addEventListener("show.bs.dropdown", () => {
            loadLatestNotifications();
            refreshUnreadCount();
        });

        document.getElementById("notifMarkAllBtn").addEventListener("click", async () => {
            try {
                await apiFetch("/api/notifications/me/read-all", { method: "PATCH" });
                setUnreadBadge(0);
                document.dispatchEvent(new CustomEvent("educore:notifications-read-all"));
                await loadLatestNotifications();
            } catch (_err) {
                // Toast shown by apiFetch
            }
        });

        document.getElementById("notifList").addEventListener("click", async (e) => {
            const item = e.target.closest(".notif-item");
            if (!item) {
                return;
            }
            if (item.dataset.notifRead !== "true") {
                try {
                    await apiFetch(`/api/notifications/${item.dataset.notifId}/read`, {
                        method: "PATCH",
                        suppressToast: true
                    });
                } catch (_err) {
                    // Still navigate; read state is best-effort
                }
            }
            if (item.dataset.notifLink) {
                window.location.href = item.dataset.notifLink;
            } else {
                item.classList.remove("notif-unread");
                item.dataset.notifRead = "true";
                refreshUnreadCount();
            }
        });

        refreshUnreadCount();
        if (notifPollTimer) {
            clearInterval(notifPollTimer);
        }
        notifPollTimer = setInterval(() => {
            if (!document.hidden) {
                refreshUnreadCount();
            }
        }, NOTIF_POLL_MS);
    }

    global.EduCoreApi = {
        apiFetch,
        downloadFile,
        getToken,
        getStoredUser,
        setAuth,
        clearAuth,
        showToast,
        requireAuth,
        hasRole,
        renderNavbar,
        escapeHtml,
        avatarHtml,
        hueOf,
        initialsOf,
        notificationIcon,
        resolveNotificationLink,
        formatRelativeTime,
        refreshUnreadCount
    };
})(window);
