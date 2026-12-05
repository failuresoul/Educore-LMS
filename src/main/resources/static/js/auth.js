(function (global) {
    "use strict";

    const api = global.EduCoreApi;

    async function handleLoginSubmit(event) {
        event.preventDefault();
        const form = event.target;
        const submitBtn = form.querySelector('button[type="submit"]');
        if (!form.checkValidity()) {
            form.classList.add("was-validated");
            form.reportValidity();
            return;
        }
        const email = document.getElementById("loginEmail").value.trim();
        const password = document.getElementById("loginPassword").value;

        submitBtn.disabled = true;
        try {
            const response = await api.apiFetch("/api/auth/login", {
                method: "POST",
                skipAuth: true,
                body: { email, password }
            });
            api.setAuth(response.token, response.user);
            api.showToast("Signed in successfully.", "success");
            window.location.href = "/dashboard.html";
        } catch (_err) {
            // Toast already shown by apiFetch
        } finally {
            submitBtn.disabled = false;
        }
    }

    async function handleRegisterSubmit(event) {
        event.preventDefault();
        const form = event.target;
        const submitBtn = form.querySelector('button[type="submit"]');
        if (!form.checkValidity()) {
            form.classList.add("was-validated");
            form.reportValidity();
            return;
        }
        const fullName = document.getElementById("registerFullName").value.trim();
        const email = document.getElementById("registerEmail").value.trim();
        const password = document.getElementById("registerPassword").value;
        const role = document.getElementById("registerRole").value;

        submitBtn.disabled = true;
        try {
            const response = await api.apiFetch("/api/auth/register", {
                method: "POST",
                skipAuth: true,
                body: { fullName, email, password, role }
            });
            api.setAuth(response.token, response.user);
            api.showToast("Account created! Redirecting to dashboard...", "success");
            window.location.href = "/dashboard.html";
        } catch (_err) {
            // Toast already shown by apiFetch
        } finally {
            submitBtn.disabled = false;
        }
    }

    async function logout() {
        try {
            if (api.getToken()) {
                await api.apiFetch("/api/auth/logout", {
                    method: "POST",
                    suppressToast: true
                });
            }
        } catch (_err) {
            // Clear local session regardless of server response
        } finally {
            api.clearAuth();
            window.location.href = "/login.html";
        }
    }

    document.addEventListener("DOMContentLoaded", () => {
        const loginForm = document.getElementById("loginForm");
        if (loginForm) {
            if (api.getToken()) {
                window.location.href = "/dashboard.html";
                return;
            }
            loginForm.addEventListener("submit", handleLoginSubmit);
        }

        const registerForm = document.getElementById("registerForm");
        if (registerForm) {
            if (api.getToken()) {
                window.location.href = "/dashboard.html";
                return;
            }
            registerForm.addEventListener("submit", handleRegisterSubmit);
        }
    });

    global.EduCoreAuth = { logout };
})(window);
