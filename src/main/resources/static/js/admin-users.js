(function (global) {
    "use strict";

    const api = global.EduCoreApi;
    const esc = api.escapeHtml;

    let currentPage = 0;
    const pageSize = 10;
    let totalPages = 1;
    let usersCache = [];
    let currentUserEmail = "";

    function renderRoleBadges(roles) {
        return (roles || [])
            .map((role) => `<span class="badge rounded-pill role-badge-${esc(role)} me-1">${esc(role)}</span>`)
            .join("");
    }

    function formatDate(iso) {
        if (!iso) {
            return "—";
        }
        return new Date(iso).toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" });
    }

    function isSelf(user) {
        return String(user.email || "").toLowerCase() === currentUserEmail;
    }

    function renderRow(user) {
        const self = isSelf(user);
        const selfActions = self
            ? `<span class="small text-muted me-2" title="You cannot disable or delete your own account">Your account</span>`
            : `
                <button type="button"
                        class="btn btn-sm ${user.enabled ? "btn-outline-warning" : "btn-outline-success"} me-1 js-toggle-status"
                        data-id="${esc(user.id)}"
                        data-next-enabled="${!user.enabled}">
                    ${user.enabled ? "Disable" : "Enable"}
                </button>
                <button type="button"
                        class="btn btn-sm btn-outline-danger js-delete-user"
                        data-id="${esc(user.id)}"
                        data-email="${esc(user.email)}">
                    Delete
                </button>
            `;

        return `
            <tr>
                <td>
                    <div class="d-flex align-items-center gap-2">
                        ${api.avatarHtml(user.fullName)}
                        <div class="min-w-0">
                            <div class="fw-semibold text-truncate">
                                ${esc(user.fullName)}
                                ${self ? `<span class="badge rounded-pill text-bg-light border ms-1">You</span>` : ""}
                            </div>
                            <div class="small text-muted text-truncate">${esc(user.email)}</div>
                        </div>
                    </div>
                </td>
                <td>${renderRoleBadges(user.roles)}</td>
                <td>
                    <span class="badge rounded-pill ${user.enabled ? "text-bg-success" : "text-bg-secondary"}">
                        <i class="bi ${user.enabled ? "bi-check-circle" : "bi-slash-circle"} me-1"></i>${user.enabled ? "Active" : "Disabled"}
                    </span>
                </td>
                <td class="small text-muted text-nowrap">${esc(formatDate(user.createdAt))}</td>
                <td class="text-end text-nowrap">
                    <button type="button" class="btn btn-sm btn-outline-secondary me-1 js-edit-user" data-id="${esc(user.id)}">
                        <i class="bi bi-pencil me-1"></i>Edit
                    </button>
                    ${selfActions}
                </td>
            </tr>
        `;
    }

    async function loadUsers(page = 0) {
        const tbody = document.getElementById("usersTableBody");
        const roleFilter = document.getElementById("roleFilter").value;
        const searchInput = document.getElementById("searchInput").value.trim();

        const params = new URLSearchParams({
            page: String(Math.max(page, 0)),
            size: String(pageSize),
            sort: "createdAt,desc"
        });
        if (roleFilter) {
            params.set("role", roleFilter);
        }
        if (searchInput) {
            params.set("search", searchInput);
        }

        tbody.innerHTML = `<tr><td colspan="5" class="text-center text-muted py-4">Loading users...</td></tr>`;

        try {
            const data = await api.apiFetch(`/api/admin/users?${params.toString()}`);
            usersCache = data.content || [];
            currentPage = data.number || 0;
            totalPages = Math.max(data.totalPages || 1, 1);

            tbody.innerHTML = usersCache.length === 0
                ? `<tr><td colspan="5" class="text-center text-muted py-4">No matching users found.</td></tr>`
                : usersCache.map(renderRow).join("");

            const total = Number(data.totalElements) || 0;
            document.getElementById("pageIndicator").textContent =
                `Page ${currentPage + 1} of ${totalPages} · ${total} user${total === 1 ? "" : "s"}`;
            document.getElementById("prevPageBtn").disabled = currentPage <= 0;
            document.getElementById("nextPageBtn").disabled = currentPage + 1 >= totalPages;
        } catch (_err) {
            tbody.innerHTML = `<tr><td colspan="5" class="text-center text-danger py-4">Failed to load users.</td></tr>`;
        }
    }

    async function toggleUserStatus(userId, nextEnabled) {
        try {
            await api.apiFetch(`/api/admin/users/${userId}/status`, {
                method: "PATCH",
                body: { enabled: nextEnabled }
            });
            api.showToast(`User ${nextEnabled ? "enabled" : "disabled"} successfully.`, "success");
            await loadUsers(currentPage);
        } catch (_err) {
            // Toast shown by apiFetch
        }
    }

    async function deleteUser(userId, email) {
        if (!window.confirm(`Are you sure you want to permanently delete ${email}?`)) {
            return;
        }
        try {
            await api.apiFetch(`/api/admin/users/${userId}`, { method: "DELETE" });
            api.showToast("User deleted.", "success");
            // Step back a page if this was the last user on it
            const page = usersCache.length === 1 && currentPage > 0 ? currentPage - 1 : currentPage;
            await loadUsers(page);
        } catch (_err) {
            // Toast shown by apiFetch (e.g., a teacher who still owns courses)
        }
    }

    function hideModal(id) {
        const modal = global.bootstrap && global.bootstrap.Modal.getInstance(document.getElementById(id));
        if (modal) {
            modal.hide();
        }
    }

    async function handleCreateUser(event) {
        event.preventDefault();
        const form = event.target;
        const submitBtn = form.querySelector('button[type="submit"]');

        submitBtn.disabled = true;
        try {
            await api.apiFetch("/api/admin/users", {
                method: "POST",
                body: {
                    fullName: document.getElementById("createFullName").value.trim(),
                    email: document.getElementById("createEmail").value.trim(),
                    password: document.getElementById("createPassword").value,
                    roles: [document.getElementById("createRole").value]
                }
            });
            form.reset();
            hideModal("createUserModal");
            api.showToast("User created successfully.", "success");
            await loadUsers(0);
        } catch (_err) {
            // Toast shown by apiFetch
        } finally {
            submitBtn.disabled = false;
        }
    }

    function openEditModal(userId) {
        const user = usersCache.find((u) => String(u.id) === String(userId));
        if (!user) {
            return;
        }
        const self = isSelf(user);
        document.getElementById("editUserId").value = String(user.id);
        document.getElementById("editFullName").value = user.fullName || "";
        document.getElementById("editEmail").value = user.email || "";
        document.querySelectorAll(".js-edit-role").forEach((box) => {
            box.checked = (user.roles || []).includes(box.value);
            box.disabled = self && box.value === "ADMIN";
        });
        document.getElementById("editSelfHint").classList.toggle("d-none", !self);
        global.bootstrap.Modal.getOrCreateInstance(document.getElementById("editUserModal")).show();
    }

    async function handleEditUser(event) {
        event.preventDefault();
        const form = event.target;
        const submitBtn = form.querySelector('button[type="submit"]');
        const userId = document.getElementById("editUserId").value;
        const user = usersCache.find((u) => String(u.id) === String(userId));
        const roles = Array.from(document.querySelectorAll(".js-edit-role"))
            .filter((box) => box.checked)
            .map((box) => box.value);

        if (roles.length === 0) {
            api.showToast("Select at least one role.", "warning");
            return;
        }

        const fullName = document.getElementById("editFullName").value.trim();
        const email = document.getElementById("editEmail").value.trim();
        const emailChanged = user && email.toLowerCase() !== String(user.email).toLowerCase();
        if (user && isSelf(user) && emailChanged
            && !window.confirm("Changing your own email signs you out. Continue?")) {
            return;
        }

        submitBtn.disabled = true;
        try {
            await api.apiFetch(`/api/admin/users/${userId}`, {
                method: "PUT",
                body: { fullName, email }
            });
            const currentRoles = [...((user && user.roles) || [])].sort().join(",");
            if ([...roles].sort().join(",") !== currentRoles) {
                await api.apiFetch(`/api/admin/users/${userId}/roles`, {
                    method: "PATCH",
                    body: { roles }
                });
            }
            hideModal("editUserModal");
            api.showToast("User updated.", "success");
            if (user && isSelf(user) && emailChanged) {
                api.clearAuth();
                window.location.href = "/login.html";
                return;
            }
            await loadUsers(currentPage);
        } catch (_err) {
            // Toast shown by apiFetch
        } finally {
            submitBtn.disabled = false;
        }
    }

    document.addEventListener("DOMContentLoaded", () => {
        if (!api.requireAuth()) {
            return;
        }
        const me = api.getStoredUser();
        if (!api.hasRole(me, "ADMIN")) {
            window.location.replace("/dashboard.html");
            return;
        }
        currentUserEmail = String((me && me.email) || "").toLowerCase();
        api.renderNavbar("admin-users.html");

        document.getElementById("filterForm").addEventListener("submit", (e) => {
            e.preventDefault();
            loadUsers(0);
        });
        document.getElementById("roleFilter").addEventListener("change", () => loadUsers(0));
        document.getElementById("prevPageBtn").addEventListener("click", () => loadUsers(currentPage - 1));
        document.getElementById("nextPageBtn").addEventListener("click", () => loadUsers(currentPage + 1));
        document.getElementById("createUserForm").addEventListener("submit", handleCreateUser);
        document.getElementById("editUserForm").addEventListener("submit", handleEditUser);

        document.getElementById("usersTableBody").addEventListener("click", (event) => {
            const editBtn = event.target.closest(".js-edit-user");
            if (editBtn) {
                openEditModal(editBtn.getAttribute("data-id"));
                return;
            }

            const toggleBtn = event.target.closest(".js-toggle-status");
            if (toggleBtn) {
                toggleUserStatus(toggleBtn.getAttribute("data-id"), toggleBtn.getAttribute("data-next-enabled") === "true");
                return;
            }

            const deleteBtn = event.target.closest(".js-delete-user");
            if (deleteBtn) {
                deleteUser(deleteBtn.getAttribute("data-id"), deleteBtn.getAttribute("data-email"));
            }
        });

        loadUsers(0);
    });
})(window);
