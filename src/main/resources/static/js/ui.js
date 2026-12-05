/*
 * EduCore LMS — shared UI interactions (no dependency on api.js).
 *   - Scroll reveal for .reveal elements
 *   - Animated number counters for [data-count-to]
 *   - Password show/hide toggles and a strength meter
 *   - Loading spinners on buttons with [data-loading-text] while they are disabled
 *   - Radio "cards" that copy their value into a hidden field ([data-sync-to])
 *   - Auth-aware blocks ([data-when-auth] / [data-when-guest]) and landing navbar scroll state
 */
(function (global) {
    "use strict";

    const TOKEN_KEY = "educore_token";
    const reduceMotion = global.matchMedia && global.matchMedia("(prefers-reduced-motion: reduce)").matches;

    document.documentElement.classList.add("js-reveal");

    // ------------------------------------------------------------- reveal

    let revealObserver = null;

    function reveal(root = document) {
        const items = root.querySelectorAll(".reveal:not(.revealed)");
        if (!("IntersectionObserver" in global) || reduceMotion) {
            items.forEach((el) => el.classList.add("revealed"));
            return;
        }
        if (!revealObserver) {
            revealObserver = new IntersectionObserver((entries) => {
                entries.forEach((entry) => {
                    if (entry.isIntersecting) {
                        entry.target.classList.add("revealed");
                        revealObserver.unobserve(entry.target);
                    }
                });
            }, { threshold: 0.12, rootMargin: "0px 0px -40px 0px" });
        }
        items.forEach((el) => revealObserver.observe(el));
    }

    // ---------------------------------------------------------- count up

    function formatCount(value, decimals) {
        return Number(value).toLocaleString(undefined, {
            minimumFractionDigits: decimals,
            maximumFractionDigits: decimals
        });
    }

    /** Animates every [data-count-to] number inside root from 0 to its target. */
    function countUp(root = document) {
        root.querySelectorAll("[data-count-to]").forEach((el) => {
            if (el.dataset.counted) {
                return;
            }
            el.dataset.counted = "true";
            const target = Number(el.dataset.countTo);
            const decimals = Number(el.dataset.decimals || 0);
            const suffix = el.dataset.suffix || "";
            if (!Number.isFinite(target) || reduceMotion) {
                el.textContent = formatCount(target || 0, decimals) + suffix;
                return;
            }
            const duration = 900;
            const start = performance.now();
            const step = (now) => {
                const t = Math.min(1, (now - start) / duration);
                const eased = 1 - Math.pow(1 - t, 3);
                el.textContent = formatCount(target * eased, decimals) + suffix;
                if (t < 1) {
                    requestAnimationFrame(step);
                }
            };
            requestAnimationFrame(step);
        });
    }

    // ---------------------------------------------------------- passwords

    function initPasswordToggles() {
        document.addEventListener("click", (e) => {
            const btn = e.target.closest(".password-toggle");
            if (!btn) {
                return;
            }
            const input = document.querySelector(btn.dataset.target);
            if (!input) {
                return;
            }
            const show = input.type === "password";
            input.type = show ? "text" : "password";
            btn.setAttribute("aria-label", show ? "Hide password" : "Show password");
            btn.setAttribute("aria-pressed", String(show));
            const icon = btn.querySelector("i");
            if (icon) {
                icon.className = show ? "bi bi-eye-slash" : "bi bi-eye";
            }
            input.focus();
        });
    }

    function passwordScore(value) {
        let score = 0;
        if (value.length >= 8) {
            score++;
        }
        if (value.length >= 12) {
            score++;
        }
        if (/[A-Z]/.test(value) && /[a-z]/.test(value)) {
            score++;
        }
        if (/\d/.test(value) && /[^A-Za-z0-9]/.test(value)) {
            score++;
        }
        return Math.min(4, score);
    }

    function initStrengthMeters() {
        const colors = ["#ef4444", "#f59e0b", "#84cc16", "#10b981"];
        const labels = ["Too weak", "Fair", "Good", "Strong"];
        document.querySelectorAll("[data-strength-meter]").forEach((input) => {
            const meter = document.querySelector(input.dataset.strengthMeter);
            const label = document.querySelector(input.dataset.strengthLabel);
            if (!meter) {
                return;
            }
            const bars = meter.querySelectorAll("span");
            const update = () => {
                const value = input.value;
                const score = value ? Math.max(1, passwordScore(value)) : 0;
                bars.forEach((bar, i) => {
                    bar.style.backgroundColor = i < score ? colors[score - 1] : "";
                });
                if (label) {
                    label.textContent = value
                        ? (value.length < 8 ? "At least 8 characters" : labels[score - 1])
                        : "Use 8+ characters with a mix of letters, numbers and symbols.";
                }
            };
            input.addEventListener("input", update);
            update();
        });
    }

    // ------------------------------------------------------ loading buttons

    /** While a [data-loading-text] button is disabled, show a spinner and its loading text. */
    function initLoadingButtons() {
        document.querySelectorAll("button[data-loading-text]").forEach((btn) => {
            const original = btn.innerHTML;
            const apply = () => {
                if (btn.disabled) {
                    btn.innerHTML = `<span class="spinner-border spinner-border-sm me-2" aria-hidden="true"></span>${btn.dataset.loadingText}`;
                } else if (btn.innerHTML !== original) {
                    btn.innerHTML = original;
                }
            };
            new MutationObserver(apply).observe(btn, { attributes: true, attributeFilter: ["disabled"] });
        });
    }

    // ------------------------------------------------------- misc helpers

    function initSyncedRadios() {
        document.querySelectorAll("input[data-sync-to]").forEach((radio) => {
            const target = document.querySelector(radio.dataset.syncTo);
            if (!target) {
                return;
            }
            radio.addEventListener("change", () => {
                if (radio.checked) {
                    target.value = radio.value;
                }
            });
            if (radio.checked) {
                target.value = radio.value;
            }
        });
    }

    function initAuthAwareBlocks() {
        const signedIn = Boolean(global.localStorage && localStorage.getItem(TOKEN_KEY));
        document.querySelectorAll("[data-when-auth]").forEach((el) => el.classList.toggle("d-none", !signedIn));
        document.querySelectorAll("[data-when-guest]").forEach((el) => el.classList.toggle("d-none", signedIn));
    }

    function initLandingNav() {
        const nav = document.querySelector(".landing-nav");
        if (!nav) {
            return;
        }
        const update = () => nav.classList.toggle("scrolled", global.scrollY > 12);
        global.addEventListener("scroll", update, { passive: true });
        update();
    }

    function initTooltips() {
        if (!global.bootstrap || !global.bootstrap.Tooltip) {
            return;
        }
        document.querySelectorAll('[data-bs-toggle="tooltip"]').forEach((el) => {
            global.bootstrap.Tooltip.getOrCreateInstance(el);
        });
    }

    /** Pages render lists after API calls; reveal and count up whatever they add. */
    function watchDynamicContent() {
        if (!("MutationObserver" in global) || !document.body) {
            return;
        }
        let scheduled = false;
        new MutationObserver(() => {
            if (scheduled) {
                return;
            }
            scheduled = true;
            requestAnimationFrame(() => {
                scheduled = false;
                reveal();
                countUp();
            });
        }).observe(document.body, { childList: true, subtree: true });
    }

    function init() {
        document.querySelectorAll("[data-year]").forEach((el) => {
            el.textContent = String(new Date().getFullYear());
        });
        initPasswordToggles();
        initStrengthMeters();
        initLoadingButtons();
        initSyncedRadios();
        initAuthAwareBlocks();
        initLandingNav();
        initTooltips();
        reveal();
        countUp();
        watchDynamicContent();
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", init);
    } else {
        init();
    }

    global.EduCoreUI = { reveal, countUp };
})(window);
