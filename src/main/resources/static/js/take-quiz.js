(function () {
    "use strict";

    if (!EduCoreApi.requireAuth()) {
        return;
    }

    EduCoreApi.renderNavbar("quizzes.html");

    const api = EduCoreApi;
    const Q = EduCoreQuiz;
    const esc = api.escapeHtml;

    const user = api.getStoredUser();
    const isStudent = api.hasRole(user, "STUDENT");

    const params = new URLSearchParams(window.location.search);
    const quizId = Number(params.get("quizId")) || null;
    const resultAttemptId = Number(params.get("attemptId")) || null;

    const app = document.getElementById("quizApp");
    const backLink = document.getElementById("backToQuizzes");

    const AUTO_SUBMIT_RETRIES = 3;
    const WARN_SECONDS = 300;
    const DANGER_SECONDS = 60;

    // State of the attempt being taken
    let attemptId = null;
    let deadlineMs = null;
    let clockOffsetMs = 0;
    let questions = [];
    let answers = {};
    let timerHandle = null;
    let submitting = false;
    let finished = false;

    function showMessage(html, variant = "muted") {
        app.innerHTML = `<div class="panel-card p-4 text-center text-${variant}">${html}</div>`;
    }

    function setBackLink(courseId) {
        if (courseId) {
            backLink.href = `/quizzes.html?courseId=${courseId}`;
        }
    }

    // ------------------------------------------------------------- storage

    const answersKey = (id) => `educore_quiz_answers_${id}`;
    const offsetKey = (id) => `educore_quiz_offset_${id}`;

    function loadSavedAnswers(id) {
        try {
            return JSON.parse(sessionStorage.getItem(answersKey(id))) || {};
        } catch (_err) {
            return {};
        }
    }

    function saveAnswers() {
        sessionStorage.setItem(answersKey(attemptId), JSON.stringify(answers));
    }

    function clearAttemptStorage(id) {
        sessionStorage.removeItem(answersKey(id));
        sessionStorage.removeItem(offsetKey(id));
    }

    // -------------------------------------------------------------- intro

    async function showIntro() {
        let quiz;
        let attempts = [];
        try {
            quiz = await api.apiFetch(`/api/quizzes/${quizId}`, { suppressToast: true });
        } catch (err) {
            showMessage(esc(err.message || "This quiz is not available."), "danger");
            return;
        }
        setBackLink(quiz.courseId);
        document.title = `${quiz.title} — EduCore LMS`;

        if (!isStudent) {
            showMessage(`Only students can take quizzes. <a href="/quizzes.html?courseId=${quiz.courseId}">Open the quiz builder</a>.`);
            return;
        }

        try {
            attempts = (await api.apiFetch(`/api/quizzes/${quizId}/attempts/me`, { suppressToast: true })) || [];
        } catch (_err) {
            attempts = [];
        }

        const status = Q.quizStatus(quiz);
        const used = attempts.length;
        const left = Math.max(0, quiz.maxAttempts - used);
        const resumable = Q.resumableAttempt(quiz, attempts);
        const lastFinished = attempts.find((a) => a.status !== "IN_PROGRESS");
        const questionCount = (quiz.questions || []).length;

        let actionHtml;
        if (resumable) {
            actionHtml = `
                <div class="alert alert-warning small mb-3">
                    You have an attempt in progress (started ${esc(Q.formatDateTime(resumable.startedAt))}).
                    The timer kept running while you were away.
                </div>
                <button type="button" id="resumeBtn" class="btn btn-warning"><i class="bi bi-play-fill me-1"></i>Resume attempt</button>`;
        } else if (status.key === "OPEN" && left > 0) {
            actionHtml = `
                <button type="button" id="startBtn" class="btn btn-primary btn-lg">
                    <i class="bi bi-play-fill me-1"></i>Start attempt ${used + 1} of ${quiz.maxAttempts}
                </button>
                ${quiz.timeLimitMinutes ? `<div class="small text-muted mt-2">The timer starts as soon as you click start and submits automatically at zero.</div>` : ""}`;
        } else {
            const reason = status.key === "UPCOMING"
                ? `This quiz opens at ${esc(Q.formatDateTime(quiz.opensAt))}.`
                : status.key === "CLOSED" ? "This quiz is closed." : "You have used all of your attempts.";
            actionHtml = `<div class="alert alert-secondary mb-0">${reason}</div>`;
        }

        app.innerHTML = `
            <div class="panel-card p-4">
                <div class="d-flex flex-wrap align-items-center gap-2 mb-2">
                    <h3 class="fw-bold mb-0">${esc(quiz.title)}</h3>
                    <span class="badge ${status.badge}">${status.label}</span>
                </div>
                ${quiz.instructions ? `<p class="text-muted text-prewrap">${esc(quiz.instructions)}</p>` : ""}
                <div class="row g-3 my-2 text-center">
                    <div class="col-6 col-md-3"><div class="stat-label">Questions</div><div class="fs-4 fw-bold">${questionCount}</div></div>
                    <div class="col-6 col-md-3"><div class="stat-label">Total marks</div><div class="fs-4 fw-bold">${Q.formatNumber(quiz.totalMarks)}</div></div>
                    <div class="col-6 col-md-3"><div class="stat-label">Time limit</div><div class="fs-4 fw-bold">${quiz.timeLimitMinutes ? `${quiz.timeLimitMinutes}m` : "None"}</div></div>
                    <div class="col-6 col-md-3"><div class="stat-label">Attempts left</div><div class="fs-4 fw-bold">${left} / ${quiz.maxAttempts}</div></div>
                </div>
                <div class="small text-muted mb-4">
                    Opens: ${esc(Q.formatDateTime(quiz.opensAt))} &bull; Closes: ${esc(Q.formatDateTime(quiz.closesAt))}
                </div>
                ${actionHtml}
                ${lastFinished ? `
                    <div class="mt-3">
                        <a href="/take-quiz.html?quizId=${quiz.id}&attemptId=${lastFinished.attemptId}" class="small">
                            View your last result (${Q.formatNumber(lastFinished.percentage)}%, ${esc(lastFinished.letterGrade || "—")})
                        </a>
                    </div>` : ""}
            </div>
        `;

        const startBtn = document.getElementById("startBtn");
        if (startBtn) {
            startBtn.addEventListener("click", async () => {
                startBtn.disabled = true;
                try {
                    const before = Date.now();
                    const response = await api.apiFetch(`/api/quizzes/${quizId}/attempts`, { method: "POST" });
                    const roundTrip = Date.now() - before;
                    // Server clock minus client clock, so the countdown matches the server's deadline
                    clockOffsetMs = new Date(response.startedAt).getTime() - (before + roundTrip / 2);
                    sessionStorage.setItem(offsetKey(response.attemptId), String(clockOffsetMs));
                    const deadline = response.deadline ? new Date(response.deadline).getTime() : null;
                    beginAttempt(response.attemptId, deadline, response.quiz);
                } catch (_err) {
                    startBtn.disabled = false;
                }
            });
        }

        const resumeBtn = document.getElementById("resumeBtn");
        if (resumeBtn) {
            resumeBtn.addEventListener("click", () => {
                clockOffsetMs = Number(sessionStorage.getItem(offsetKey(resumable.attemptId))) || 0;
                beginAttempt(resumable.attemptId, Q.attemptDeadline(quiz, resumable.startedAt), quiz);
            });
        }
    }

    // ------------------------------------------------------------ attempt

    /** Deterministic shuffle so a resumed attempt keeps the same question order. */
    function seededShuffle(items, seed) {
        const result = items.slice();
        let state = seed >>> 0 || 1;
        const random = () => {
            state = (state + 0x6d2b79f5) >>> 0;
            let t = state;
            t = Math.imul(t ^ (t >>> 15), t | 1);
            t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
            return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
        };
        for (let i = result.length - 1; i > 0; i--) {
            const j = Math.floor(random() * (i + 1));
            [result[i], result[j]] = [result[j], result[i]];
        }
        return result;
    }

    function beginAttempt(id, deadline, quiz) {
        attemptId = id;
        deadlineMs = deadline;
        answers = loadSavedAnswers(id);

        const ordered = (quiz.questions || []).slice().sort((a, b) => a.position - b.position);
        questions = quiz.shuffleQuestions ? seededShuffle(ordered, id) : ordered;

        app.innerHTML = `
            <div class="quiz-timer panel-card px-3 py-2 mb-3 d-flex flex-wrap justify-content-between align-items-center gap-2" id="timerBar">
                <div>
                    <div class="fw-bold">${esc(quiz.title)}</div>
                    <div class="small text-muted" id="answeredCount"></div>
                </div>
                <div class="d-flex align-items-center gap-3">
                    <div class="fs-4 fw-bold font-monospace" id="timerDisplay" aria-live="polite">
                        ${deadlineMs ? "--:--" : `<span class="fs-6 text-muted fw-normal">No time limit</span>`}
                    </div>
                    <button type="button" class="btn btn-primary" id="submitBtn"><i class="bi bi-check2-circle me-1"></i>Submit</button>
                </div>
            </div>
            <form id="attemptForm" class="vstack gap-3" novalidate>
                ${questions.map((q, i) => renderQuestion(q, i)).join("")}
                <div class="text-end">
                    <button type="submit" class="btn btn-primary btn-lg"><i class="bi bi-check2-circle me-1"></i>Submit answers</button>
                </div>
            </form>
        `;

        const form = document.getElementById("attemptForm");
        form.addEventListener("change", onAnswerChange);
        form.addEventListener("submit", (e) => {
            e.preventDefault();
            submitAttempt(false);
        });
        document.getElementById("submitBtn").addEventListener("click", () => submitAttempt(false));
        window.addEventListener("beforeunload", warnBeforeLeave);

        updateAnsweredCount();
        if (deadlineMs) {
            tick();
            timerHandle = setInterval(tick, 1000);
        }
    }

    function renderQuestion(q, index) {
        const multiple = q.type === "MULTIPLE_CHOICE";
        const selected = new Set(answers[q.id] || []);
        const options = (q.options || []).slice().sort((a, b) => a.position - b.position);
        return `
            <div class="panel-card p-3 p-md-4 question-card">
                <div class="d-flex justify-content-between gap-2 mb-3">
                    <div class="fw-semibold"><span class="text-muted me-1">Q${index + 1}.</span><span class="text-prewrap">${esc(q.text)}</span></div>
                    <span class="badge bg-primary-subtle text-primary align-self-start text-nowrap">${Q.formatNumber(q.marks)} mark${q.marks === 1 ? "" : "s"}</span>
                </div>
                ${multiple ? `<div class="small text-muted mb-2">Select all that apply.</div>` : ""}
                ${options.map((o) => `
                    <div class="form-check">
                        <input class="form-check-input" type="${multiple ? "checkbox" : "radio"}"
                               name="q-${q.id}" id="opt-${o.id}" value="${o.id}" data-question-id="${q.id}"
                               ${selected.has(o.id) ? "checked" : ""}>
                        <label class="form-check-label w-100" for="opt-${o.id}">${esc(o.text)}</label>
                    </div>
                `).join("")}
            </div>
        `;
    }

    function onAnswerChange(e) {
        const input = e.target;
        if (!input.dataset.questionId) {
            return;
        }
        const qid = input.dataset.questionId;
        const checked = document.querySelectorAll(`input[name="q-${qid}"]:checked`);
        answers[qid] = Array.from(checked).map((el) => Number(el.value));
        if (!answers[qid].length) {
            delete answers[qid];
        }
        saveAnswers();
        updateAnsweredCount();
    }

    function answeredCount() {
        return questions.filter((q) => (answers[q.id] || []).length > 0).length;
    }

    function updateAnsweredCount() {
        const el = document.getElementById("answeredCount");
        if (el) {
            el.textContent = `${answeredCount()} of ${questions.length} answered`;
        }
    }

    function formatRemaining(totalSeconds) {
        const s = Math.max(0, totalSeconds);
        const hours = Math.floor(s / 3600);
        const minutes = Math.floor((s % 3600) / 60);
        const seconds = s % 60;
        const mm = String(minutes).padStart(2, "0");
        const ss = String(seconds).padStart(2, "0");
        return hours > 0 ? `${hours}:${mm}:${ss}` : `${mm}:${ss}`;
    }

    function tick() {
        const remaining = Math.ceil((deadlineMs - (Date.now() + clockOffsetMs)) / 1000);
        const display = document.getElementById("timerDisplay");
        const bar = document.getElementById("timerBar");
        if (!display || !bar) {
            return;
        }
        display.textContent = formatRemaining(remaining);
        bar.classList.toggle("quiz-timer-warning", remaining <= WARN_SECONDS && remaining > DANGER_SECONDS);
        bar.classList.toggle("quiz-timer-danger", remaining <= DANGER_SECONDS);
        display.classList.toggle("text-danger", remaining <= DANGER_SECONDS);

        if (remaining <= 0) {
            clearInterval(timerHandle);
            timerHandle = null;
            submitAttempt(true);
        }
    }

    function warnBeforeLeave(e) {
        if (!finished) {
            e.preventDefault();
            e.returnValue = "";
        }
    }

    function setSubmitDisabled(disabled) {
        document.querySelectorAll("#submitBtn, #attemptForm button[type='submit'], #attemptForm input")
            .forEach((el) => { el.disabled = disabled; });
    }

    async function submitAttempt(auto, retry = 0) {
        if (submitting || finished) {
            return;
        }
        if (!auto) {
            const unanswered = questions.length - answeredCount();
            const message = unanswered > 0
                ? `You have ${unanswered} unanswered question${unanswered === 1 ? "" : "s"}. Submit anyway?`
                : "Submit your answers? You cannot change them afterwards.";
            if (!window.confirm(message)) {
                return;
            }
        }

        submitting = true;
        setSubmitDisabled(true);
        if (auto && retry === 0) {
            api.showToast("Time is up. Submitting your answers...", "warning");
        }

        const payload = {};
        Object.entries(answers).forEach(([qid, optionIds]) => {
            if (optionIds && optionIds.length) {
                payload[qid] = optionIds;
            }
        });

        try {
            const result = await api.apiFetch(`/api/attempts/${attemptId}/submit`, {
                method: "POST",
                body: payload,
                suppressToast: auto
            });
            finishAttempt();
            api.showToast("Quiz submitted.", "success");
            await showResult(result);
        } catch (err) {
            submitting = false;
            if (err.status === 409) {
                // Already finalized (e.g. submitted from another tab): show the stored result
                finishAttempt();
                await loadResult(attemptId);
            } else if (err.status === 400) {
                finishAttempt();
                showMessage(`${esc(err.message)}<div class="mt-3"><a href="${backLink.href}">Back to quizzes</a></div>`, "danger");
            } else if (auto && retry < AUTO_SUBMIT_RETRIES) {
                setTimeout(() => submitAttempt(true, retry + 1), 3000);
            } else {
                setSubmitDisabled(false);
                if (auto) {
                    api.showToast("Automatic submission failed. Please press Submit now.", "danger");
                }
            }
        }
    }

    function finishAttempt() {
        finished = true;
        if (timerHandle) {
            clearInterval(timerHandle);
            timerHandle = null;
        }
        window.removeEventListener("beforeunload", warnBeforeLeave);
        clearAttemptStorage(attemptId);
    }

    // ------------------------------------------------------------- result

    async function loadResult(id) {
        try {
            const result = await api.apiFetch(`/api/attempts/${id}`, { suppressToast: true });
            await showResult(result);
        } catch (err) {
            showMessage(esc(err.message || "Could not load this result."), "danger");
        }
    }

    async function showResult(result) {
        const url = new URL(window.location.href);
        url.searchParams.set("quizId", String(result.quizId));
        url.searchParams.set("attemptId", String(result.attemptId));
        window.history.replaceState({}, "", url);
        document.title = `Result: ${result.quizTitle} — EduCore LMS`;

        let quiz = null;
        try {
            quiz = await api.apiFetch(`/api/quizzes/${result.quizId}`, { suppressToast: true });
            setBackLink(quiz.courseId);
        } catch (_err) {
            quiz = null;
        }

        const pct = result.percentage !== null && result.percentage !== undefined ? result.percentage : 0;
        const barClass = pct >= 80 ? "bg-success" : pct >= 50 ? "bg-primary" : pct >= 40 ? "bg-warning" : "bg-danger";
        const statusBadge = result.status === "EXPIRED"
            ? `<span class="badge bg-danger-subtle text-danger">Submitted after time limit</span>`
            : result.status === "IN_PROGRESS"
                ? `<span class="badge bg-warning-subtle text-warning">In progress</span>`
                : `<span class="badge bg-success-subtle text-success">Submitted</span>`;

        app.innerHTML = `
            <div class="panel-card p-4 mb-3">
                <div class="d-flex flex-wrap justify-content-between align-items-start gap-2 mb-3">
                    <div>
                        <div class="stat-label">Result</div>
                        <h3 class="fw-bold mb-1">${esc(result.quizTitle)}</h3>
                        <div class="small text-muted">
                            Attempt ${result.attemptNumber} &bull; Submitted ${esc(Q.formatDateTime(result.submittedAt))}
                            ${result.studentName && !isStudent ? ` &bull; ${esc(result.studentName)}` : ""}
                        </div>
                    </div>
                    ${statusBadge}
                </div>
                <div class="row g-3 text-center align-items-center">
                    <div class="col-md-4">
                        <div class="stat-label">Score</div>
                        <div class="result-score">${Q.formatNumber(result.score)}<span class="fs-4 text-muted"> / ${Q.formatNumber(result.totalMarks)}</span></div>
                    </div>
                    <div class="col-md-4">
                        <div class="stat-label">Percentage</div>
                        <div class="result-score">${Q.formatNumber(pct)}%</div>
                    </div>
                    <div class="col-md-4">
                        <div class="stat-label">Letter grade</div>
                        <div class="result-score text-primary">${esc(result.letterGrade || "—")}</div>
                    </div>
                </div>
                <div class="progress mt-4" role="progressbar" aria-label="Score percentage" aria-valuenow="${pct}" aria-valuemin="0" aria-valuemax="100" style="height: 10px;">
                    <div class="progress-bar ${barClass}" style="width: ${Math.min(100, pct)}%"></div>
                </div>
                <div class="d-flex flex-wrap gap-2 mt-4">
                    <a href="${backLink.href}" class="btn btn-outline-secondary btn-sm">Back to quizzes</a>
                    ${isStudent ? `<a href="/take-quiz.html?quizId=${result.quizId}" class="btn btn-outline-primary btn-sm">Quiz overview</a>` : ""}
                    ${isStudent ? `<a href="/progress.html" class="btn btn-outline-primary btn-sm">My progress</a>` : ""}
                </div>
            </div>
            ${renderReview(result, quiz)}
        `;
    }

    function renderReview(result, quiz) {
        if (!quiz || !quiz.questions || !quiz.questions.length) {
            return "";
        }
        const answersByQuestion = new Map((result.answers || []).map((a) => [a.questionId, a]));
        const revealed = result.answersRevealed;
        const ordered = quiz.questions.slice().sort((a, b) => a.position - b.position);

        const items = ordered.map((q, i) => {
            const answer = answersByQuestion.get(q.id);
            const selected = new Set(answer ? answer.selectedOptionIds || [] : []);
            const correct = new Set(answer && answer.correctOptionIds ? answer.correctOptionIds : []);
            const awarded = answer ? answer.marksAwarded : 0;
            const options = (q.options || []).slice().sort((a, b) => a.position - b.position);

            return `
                <div class="panel-card p-3 p-md-4 question-card">
                    <div class="d-flex justify-content-between gap-2 mb-3">
                        <div class="fw-semibold"><span class="text-muted me-1">Q${i + 1}.</span><span class="text-prewrap">${esc(q.text)}</span></div>
                        <span class="badge ${awarded >= q.marks ? "bg-success-subtle text-success" : awarded > 0 ? "bg-warning-subtle text-warning" : "bg-danger-subtle text-danger"} align-self-start text-nowrap">
                            ${Q.formatNumber(awarded)} / ${Q.formatNumber(q.marks)}
                        </span>
                    </div>
                    ${options.map((o) => {
                        let cls = "";
                        let icon = "";
                        if (revealed && correct.has(o.id)) {
                            cls = "answer-correct";
                            icon = `<i class="bi bi-check-circle-fill text-success ms-2"></i>`;
                        } else if (revealed && selected.has(o.id)) {
                            cls = "answer-wrong";
                            icon = `<i class="bi bi-x-circle-fill text-danger ms-2"></i>`;
                        }
                        return `
                            <div class="form-check ${cls}">
                                <input class="form-check-input" type="${q.type === "MULTIPLE_CHOICE" ? "checkbox" : "radio"}" disabled ${selected.has(o.id) ? "checked" : ""}>
                                <label class="form-check-label">${esc(o.text)}${icon}</label>
                            </div>
                        `;
                    }).join("")}
                    ${selected.size ? "" : `<div class="small text-muted">Not answered.</div>`}
                </div>
            `;
        }).join("");

        return `
            <h5 class="fw-bold mt-4 mb-3">Your answers</h5>
            ${revealed ? "" : `<div class="alert alert-info small">Correct answers will be shown here after the quiz closes.</div>`}
            <div class="vstack gap-3">${items}</div>
        `;
    }

    // --------------------------------------------------------------- init

    if (resultAttemptId) {
        loadResult(resultAttemptId);
    } else if (quizId) {
        showIntro();
    } else {
        showMessage(`No quiz selected. <a href="/quizzes.html">Choose a quiz</a>.`);
    }
})();
