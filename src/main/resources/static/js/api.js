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

    function renderNavbar(activeFile) {
        const mount = document.getElementById("appNavbar");
        if (!mount) {
            return;
        }
        const user = getStoredUser();
        const isAdmin = hasRole(user, "ADMIN");
        const navItems = [
            { href: "/dashboard.html", label: "Dashboard" },
            { href: "/courses.html", label: "Courses" },
            { href: "/assignments.html", label: "Assignments" },
            { href: "/quizzes.html", label: "Quizzes" },
            { href: "/notices.html", label: "Notices" },
            { href: "/forum.html", label: "Forum" },
            { href: "/progress.html", label: "Progress" }
        ];

        if (isAdmin) {
            navItems.push({ href: "/admin-users.html", label: "Users" });
        }

        const linksHtml = navItems
            .map((item) => {
                const isActive = activeFile && item.href.endsWith(activeFile);
                return `<li class="nav-item"><a class="nav-link ${isActive ? "active" : ""}" href="${item.href}">${item.label}</a></li>`;
            })
            .join("");

        const userBadgeHtml = user
            ? `
                <div class="d-flex align-items-center gap-2 ms-lg-3 mt-2 mt-lg-0">
                    <span class="text-white-50 small">${escapeHtml(user.fullName || user.email)}</span>
                    <button type="button" id="logoutBtn" class="btn btn-outline-light btn-sm">Logout</button>
                </div>
            `
            : `
                <div class="d-flex align-items-center gap-2 ms-lg-3 mt-2 mt-lg-0">
                    <a href="/login.html" class="btn btn-outline-light btn-sm">Login</a>
                    <a href="/register.html" class="btn btn-light btn-sm text-primary fw-semibold">Register</a>
                </div>
            `;

        mount.innerHTML = `
            <nav class="navbar navbar-expand-lg navbar-dark navbar-educore">
                <div class="container">
                    <a class="navbar-brand" href="/dashboard.html">EduCore LMS</a>
                    <button class="navbar-toggler" type="button" data-bs-toggle="collapse" data-bs-target="#educoreNavMenu" aria-controls="educoreNavMenu" aria-expanded="false" aria-label="Toggle navigation">
                        <span class="navbar-toggler-icon"></span>
                    </button>
                    <div class="collapse navbar-collapse" id="educoreNavMenu">
                        <ul class="navbar-nav me-auto mb-2 mb-lg-0">
                            ${linksHtml}
                        </ul>
                        ${userBadgeHtml}
                    </div>
                </div>
            </nav>
        `;

        const logoutBtn = document.getElementById("logoutBtn");
        if (logoutBtn) {
            logoutBtn.addEventListener("click", () => {
                if (global.EduCoreAuth && typeof global.EduCoreAuth.logout === "function") {
                    global.EduCoreAuth.logout();
                } else {
                    clearAuth();
                    window.location.href = "/login.html";
                }
            });
        }
    }

    global.EduCoreApi = {
        apiFetch,
        getToken,
        getStoredUser,
        setAuth,
        clearAuth,
        showToast,
        requireAuth,
        hasRole,
        renderNavbar,
        escapeHtml
    };
})(window);
