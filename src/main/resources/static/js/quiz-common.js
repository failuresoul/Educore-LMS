(function (global) {
    "use strict";

    /** Open/closed state of a quiz from its publish flag and time window. */
    function quizStatus(quiz, now = Date.now()) {
        if (!quiz.published) {
            return { key: "DRAFT", label: "Draft", badge: "bg-secondary-subtle text-secondary" };
        }
        if (quiz.opensAt && now < new Date(quiz.opensAt).getTime()) {
            return { key: "UPCOMING", label: "Opens soon", badge: "bg-info-subtle text-info" };
        }
        if (quiz.closesAt && now > new Date(quiz.closesAt).getTime()) {
            return { key: "CLOSED", label: "Closed", badge: "bg-danger-subtle text-danger" };
        }
        return { key: "OPEN", label: "Open", badge: "bg-success-subtle text-success" };
    }

    /** Mirrors the server: start + time limit, capped by closesAt; null when neither applies. */
    function attemptDeadline(quiz, startedAt) {
        const start = new Date(startedAt).getTime();
        const limitEnd = quiz.timeLimitMinutes ? start + quiz.timeLimitMinutes * 60000 : null;
        const closes = quiz.closesAt ? new Date(quiz.closesAt).getTime() : null;
        if (limitEnd !== null && closes !== null) {
            return Math.min(limitEnd, closes);
        }
        return limitEnd !== null ? limitEnd : closes;
    }

    /** The newest IN_PROGRESS attempt whose deadline has not passed, if any. */
    function resumableAttempt(quiz, attempts, now = Date.now()) {
        const latest = (attempts || []).find((a) => a.status === "IN_PROGRESS");
        if (!latest) {
            return null;
        }
        const deadline = attemptDeadline(quiz, latest.startedAt);
        return deadline === null || deadline > now ? latest : null;
    }

    function formatDateTime(iso) {
        return iso ? new Date(iso).toLocaleString() : "—";
    }

    /** ISO instant -> value for <input type="datetime-local"> in the user's local time. */
    function toLocalInput(iso) {
        if (!iso) {
            return "";
        }
        const d = new Date(iso);
        d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
        return d.toISOString().slice(0, 16);
    }

    function fromLocalInput(value) {
        return value ? new Date(value).toISOString() : null;
    }

    function typeLabel(type) {
        return {
            SINGLE_CHOICE: "Single choice",
            MULTIPLE_CHOICE: "Multiple choice",
            TRUE_FALSE: "True / False"
        }[type] || type;
    }

    function formatNumber(value) {
        if (value === null || value === undefined) {
            return "—";
        }
        return Number.isInteger(value) ? String(value) : Number(value).toFixed(1);
    }

    global.EduCoreQuiz = {
        quizStatus,
        attemptDeadline,
        resumableAttempt,
        formatDateTime,
        toLocalInput,
        fromLocalInput,
        typeLabel,
        formatNumber
    };
})(window);
