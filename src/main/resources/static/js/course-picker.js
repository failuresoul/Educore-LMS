(function (global) {
    "use strict";

    const api = global.EduCoreApi;
    let cachedCourses = null;

    /**
     * Courses relevant to the current user: enrolled courses for students, taught courses for teachers.
     * Admins usually teach nothing, so they fall back to the published course catalog.
     */
    async function loadMyCourses() {
        if (cachedCourses) {
            return cachedCourses;
        }
        const user = api.getStoredUser();
        let courses = [];
        try {
            courses = (await api.apiFetch("/api/courses/my", { suppressToast: true })) || [];
        } catch (_err) {
            courses = [];
        }
        if (!courses.length && api.hasRole(user, "ADMIN")) {
            try {
                const page = await api.apiFetch("/api/courses?page=0&size=100", { suppressToast: true });
                courses = (page && page.content) || [];
            } catch (_err) {
                courses = [];
            }
        }
        cachedCourses = courses;
        return courses;
    }

    /**
     * Fills a <select> with the user's courses and keeps ?courseId= in the URL in sync.
     * Returns the selected course id (from the URL, else the first course), or null when there are none.
     */
    async function bindCourseSelect(select, onChange) {
        const params = new URLSearchParams(window.location.search);
        let selectedId = params.get("courseId") ? Number(params.get("courseId")) : null;
        const courses = await loadMyCourses();

        if (!courses.length) {
            select.innerHTML = `<option value="">No courses available</option>`;
            select.disabled = true;
            return null;
        }

        if (!selectedId || !courses.some((c) => c.id === selectedId)) {
            selectedId = courses[0].id;
        }

        select.innerHTML = courses
            .map((c) => `<option value="${c.id}">${api.escapeHtml(c.code)} — ${api.escapeHtml(c.title)}</option>`)
            .join("");
        select.value = String(selectedId);
        setCourseInUrl(selectedId);

        select.addEventListener("change", () => {
            const id = Number(select.value);
            setCourseInUrl(id);
            onChange(id);
        });

        return selectedId;
    }

    function setCourseInUrl(courseId) {
        const url = new URL(window.location.href);
        url.searchParams.set("courseId", String(courseId));
        window.history.replaceState({}, "", url);
    }

    function findCourse(courseId) {
        return (cachedCourses || []).find((c) => c.id === courseId) || null;
    }

    global.EduCoreCourses = { loadMyCourses, bindCourseSelect, findCourse };
})(window);
