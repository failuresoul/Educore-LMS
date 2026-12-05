(function (global) {
    "use strict";

    const api = global.EduCoreApi;
    const esc = api.escapeHtml;

    let currentPage = 0;
    const pageSize = 10;
    let totalPages = 1;

    function renderRoleBadges(roles) {
        return (roles || [])
            .map((role) => `<span class="badge rounded-pill role-badge-${esc(role)} me-1">${esc(role)}</span>`)
            .join("");
    }

    async function loadUsers(page = 0) {
        const tbody = document.getElementById("usersTableBody");
        const roleFilter = document.getElementById("roleFilter").value;
        const searchInput = document.getElementById("searchInput").value.trim();

        const params = new URLSearchParams({
            page: String(page),
            size: String(pageSize)
        });
        if (roleFilter) {
            params.set("role", roleFilter);
        }
        if (searchInput) {
            params.set("search", searchInput);
        }

        tbody.innerHTML = `<tr><td colspan="6" class="text-center text-muted py-4">Loading users...</td></tr>`;

        try {
            const data = await api.apiFetch(`/api/admin/users?${params.toString()}`);
            const users = data.content || [];
            currentPage = data.number || 0;
            totalPages = Math.max(data.totalPages || 1, 1);

            if (users.length === 0) {
                tbody.innerHTML = `<tr><td colspan="6" class="text-center text-muted py-4">No matching users found.</td></tr>`;
            } else {
                tbody.innerHTML = users.map((user) => `
                    <tr>
                        <td>${esc(user.id)}</td>
                        <td class="fw-medium">${esc(user.fullName)}</td>
                        <td>${esc(user.email)}</td>
                        <td>${renderRoleBadges(user.roles)}</td>
                        <td>
                            <span class="badge ${user.enabled ? "text-bg-success" : "text-bg-secondary"}">
                                ${user.enabled ? "Enabled" : "Disabled"}
                            </span>
                        </td>
                        <td class="text-end text-nowrap">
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
                        </td>
                    </tr>
                `).join("");
            }

            document.getElementById("pageIndicator").textContent = `Page ${currentPage + 1} of ${totalPages}`;
            document.getElementById("prevPageBtn").disabled = currentPage <= 0;
            document.getElementById("nextPageBtn").disabled = currentPage + 1 >= totalPages;
        } catch (_err) {
            tbody.innerHTML = `<tr><td colspan="6" class="text-center text-danger py-4">Failed to load users.</td></tr>`;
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
            await api.apiFetch(`/api/admin/users/${userId}`, {
                method: "DELETE"
            });
            api.showToast("User deleted.", "success");
            await loadUsers(currentPage);
        } catch (_err) {
            // Toast shown by apiFetch (e.g., 400 when attempting to delete own account)
        }
    }

    async function handleCreateUser(event) {
        event.preventDefault();
        const form = event.target;
        const submitBtn = form.querySelector('button[type="submit"]');
        const fullName = document.getElementById("createFullName").value.trim();
        const email = document.getElementById("createEmail").value.trim();
        const password = document.getElementById("createPassword").value;
        const role = document.getElementById("createRole").value;

        submitBtn.disabled = true;
        try {
            await api.apiFetch("/api/admin/users", {
                method: "POST",
                body: {
                    fullName,
                    email,
                    password,
                    roles: [role]
                }
            });
            form.reset();
            const modalEl = document.getElementById("createUserModal");
            const modal = global.bootstrap && global.bootstrap.Modal.getInstance(modalEl);
            if (modal) {
                modal.hide();
            }
            api.showToast("User created successfully.", "success");
            await loadUsers(0);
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
        api.renderNavbar("admin-users.html");

        document.getElementById("filterForm").addEventListener("submit", (e) => {
            e.preventDefault();
            loadUsers(0);
        });
        document.getElementById("roleFilter").addEventListener("change", () => loadUsers(0));
        document.getElementById("prevPageBtn").addEventListener("click", () => loadUsers(currentPage - 1));
        document.getElementById("nextPageBtn").addEventListener("click", () => loadUsers(currentPage + 1));
        document.getElementById("createUserForm").addEventListener("submit", handleCreateUser);

        document.getElementById("usersTableBody").addEventListener("click", (event) => {
            const toggleBtn = event.target.closest(".js-toggle-status");
            if (toggleBtn) {
                const userId = toggleBtn.getAttribute("data-id");
                const nextEnabled = toggleBtn.getAttribute("data-next-enabled") === "true";
                toggleUserStatus(userId, nextEnabled);
                return;
            }

            const deleteBtn = event.target.closest(".js-delete-user");
            if (deleteBtn) {
                const userId = deleteBtn.getAttribute("data-id");
                const email = deleteBtn.getAttribute("data-email");
                deleteUser(userId, email);
            }
        });

        loadUsers(0);
    });
})(window);
