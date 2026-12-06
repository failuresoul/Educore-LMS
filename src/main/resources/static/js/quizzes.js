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
    const isAdmin = api.hasRole(user, "ADMIN");
    const isTeacher = api.hasRole(user, "TEACHER");
    const canManage = isTeacher || isAdmin;

    const courseSelect = document.getElementById("courseSelect");
    const quizList = document.getElementById("quizList");
    const newQuizBtn = document.getElementById("newQuizBtn");

    const quizModal = new bootstrap.Modal(document.getElementById("quizModal"));
    const quizForm = document.getElementById("quizForm");
    const quizModalLabel = document.getElementById("quizModalLabel");
    const quizIdInput = document.getElementById("quizIdInput");
    const quizTitleInput = document.getElementById("quizTitleInput");
    const quizInstructionsInput = document.getElementById("quizInstructionsInput");
    const quizOpensAtInput = document.getElementById("quizOpensAtInput");
    const quizClosesAtInput = document.getElementById("quizClosesAtInput");
    const quizTimeLimitInput = document.getElementById("quizTimeLimitInput");
    const quizMaxAttemptsInput = document.getElementById("quizMaxAttemptsInput");
    const quizShuffleInput = document.getElementById("quizShuffleInput");

    const questionModal = new bootstrap.Modal(document.getElementById("questionModal"));
    const questionForm = document.getElementById("questionForm");
    const questionModalLabel = document.getElementById("questionModalLabel");
    const questionQuizIdInput = document.getElementById("questionQuizIdInput");
    const questionIdInput = document.getElementById("questionIdInput");
    const questionTextInput = document.getElementById("questionTextInput");
    const questionTypeInput = document.getElementById("questionTypeInput");
    const questionMarksInput = document.getElementById("questionMarksInput");
    const optionsEditor = document.getElementById("optionsEditor");
    const optionsHint = document.getElementById("optionsHint");
    const addOptionBtn = document.getElementById("addOptionBtn");

    let selectedCourseId = null;
    let quizzesCache = [];

    if (canManage) {
        newQuizBtn.classList.remove("d-none");
        document.getElementById("quizzesSubtitle").textContent = "Build quizzes, add questions, and publish them to students.";
    }

    // ------------------------------------------------------------------ list

    async function loadQuizzes() {
        if (!selectedCourseId) {
            quizList.innerHTML = `<div class="panel-card p-4 text-center text-muted">You are not part of any course yet.</div>`;
            return;
        }
        quizList.innerHTML = `<div class="panel-card p-4 text-center text-muted">Loading quizzes...</div>`;
        try {
            quizzesCache = (await api.apiFetch(`/api/courses/${selectedCourseId}/quizzes`)) || [];
        } catch (_err) {
            quizList.innerHTML = `<div class="panel-card p-4 text-center text-danger">Failed to load quizzes.</div>`;
            return;
        }

        if (!quizzesCache.length) {
            quizList.innerHTML = `<div class="panel-card p-4 text-center text-muted">
                ${canManage ? "No quizzes yet. Use <strong>New Quiz</strong> to create one." : "No quizzes are available for this course yet."}
            </div>`;
            return;
        }

        const attemptsByQuiz = new Map();
        if (isStudent) {
            await Promise.all(quizzesCache.map(async (quiz) => {
                try {
                    const attempts = await api.apiFetch(`/api/quizzes/${quiz.id}/attempts/me`, { suppressToast: true });
                    attemptsByQuiz.set(quiz.id, attempts || []);
                } catch (_err) {
                    attemptsByQuiz.set(quiz.id, []);
                }
            }));
        }

        quizList.innerHTML = quizzesCache
            .map((quiz) => (canManage ? renderTeacherQuiz(quiz) : renderStudentQuiz(quiz, attemptsByQuiz.get(quiz.id) || [])))
            .join("");
    }

    function quizMeta(quiz) {
        const questionCount = (quiz.questions || []).length;
        return `
            <div class="small text-muted d-flex flex-wrap gap-3">
                <span><i class="bi bi-calendar-event me-1"></i>Opens: <strong>${esc(Q.formatDateTime(quiz.opensAt))}</strong></span>
                <span><i class="bi bi-calendar-x me-1"></i>Closes: <strong>${esc(Q.formatDateTime(quiz.closesAt))}</strong></span>
                <span><i class="bi bi-stopwatch me-1"></i>${quiz.timeLimitMinutes ? `${quiz.timeLimitMinutes} min` : "No time limit"}</span>
                <span><i class="bi bi-list-ol me-1"></i>${questionCount} question${questionCount === 1 ? "" : "s"}</span>
                <span><i class="bi bi-award me-1"></i>${Q.formatNumber(quiz.totalMarks)} marks</span>
            </div>
        `;
    }

    function renderStudentQuiz(quiz, attempts) {
        const status = Q.quizStatus(quiz);
        const used = attempts.length;
        const left = Math.max(0, quiz.maxAttempts - used);
        const resumable = Q.resumableAttempt(quiz, attempts);
        const lastFinished = attempts.find((a) => a.status !== "IN_PROGRESS");

        const attemptsBadge = left > 0
            ? `<span class="badge bg-primary-subtle text-primary">${left} of ${quiz.maxAttempts} attempt${quiz.maxAttempts === 1 ? "" : "s"} left</span>`
            : `<span class="badge bg-secondary-subtle text-secondary">No attempts left</span>`;

        let action;
        if (resumable) {
            action = `<a href="/take-quiz.html?quizId=${quiz.id}" class="btn btn-warning btn-sm"><i class="bi bi-play-fill me-1"></i>Resume attempt</a>`;
        } else if (status.key === "OPEN" && left > 0) {
            action = `<a href="/take-quiz.html?quizId=${quiz.id}" class="btn btn-primary btn-sm"><i class="bi bi-play-fill me-1"></i>${used ? "Try again" : "Start quiz"}</a>`;
        } else {
            const reason = status.key === "UPCOMING" ? "Not open yet" : status.key === "CLOSED" ? "Quiz closed" : "No attempts left";
            action = `<button type="button" class="btn btn-outline-secondary btn-sm" disabled>${reason}</button>`;
        }

        const resultLink = lastFinished
            ? `<a href="/take-quiz.html?quizId=${quiz.id}&attemptId=${lastFinished.attemptId}" class="btn btn-outline-primary btn-sm">
                   Last result: ${Q.formatNumber(lastFinished.percentage)}% (${esc(lastFinished.letterGrade || "—")})
               </a>`
            : "";

        return `
            <div class="panel-card p-3 p-md-4">
                <div class="d-flex flex-wrap align-items-center gap-2 mb-1">
                    <h5 class="fw-bold mb-0">${esc(quiz.title)}</h5>
                    <span class="badge ${status.badge}">${status.label}</span>
                    ${attemptsBadge}
                </div>
                ${quiz.instructions ? `<p class="text-muted mb-2 text-prewrap">${esc(quiz.instructions)}</p>` : ""}
                ${quizMeta(quiz)}
                <div class="d-flex flex-wrap gap-2 mt-3">
                    ${action}
                    ${resultLink}
                </div>
            </div>
        `;
    }

    function renderTeacherQuiz(quiz) {
        const status = Q.quizStatus(quiz);
        const questions = quiz.questions || [];

        const questionsHtml = questions.length
            ? questions.map((q, i) => `
                <div class="border rounded p-3 mb-2 bg-white">
                    <div class="d-flex flex-wrap justify-content-between gap-2">
                        <div class="fw-semibold">${i + 1}. <span class="text-prewrap">${esc(q.text)}</span></div>
                        <div class="d-flex align-items-center gap-2 text-nowrap">
                            <span class="badge bg-light text-dark border">${esc(Q.typeLabel(q.type))}</span>
                            <span class="badge bg-primary-subtle text-primary">${Q.formatNumber(q.marks)} mark${q.marks === 1 ? "" : "s"}</span>
                            <button type="button" class="btn btn-link btn-sm p-0" data-action="edit-question" data-quiz-id="${quiz.id}" data-id="${q.id}" title="Edit question"><i class="bi bi-pencil"></i></button>
                            <button type="button" class="btn btn-link btn-sm p-0 text-danger" data-action="delete-question" data-id="${q.id}" title="Delete question"><i class="bi bi-trash"></i></button>
                        </div>
                    </div>
                    <ul class="list-unstyled small mb-0 mt-2">
                        ${(q.options || []).map((o) => `
                            <li class="${o.correct ? "text-success fw-semibold" : "text-muted"}">
                                <i class="bi ${o.correct ? "bi-check-circle-fill" : "bi-circle"} me-1"></i>${esc(o.text)}
                            </li>
                        `).join("")}
                    </ul>
                </div>
            `).join("")
            : `<div class="text-muted small border rounded p-3 bg-white">No questions yet. Add at least one before publishing.</div>`;

        const publishBtn = quiz.published
            ? `<button type="button" class="btn btn-outline-warning btn-sm" data-action="unpublish" data-id="${quiz.id}"><i class="bi bi-eye-slash me-1"></i>Unpublish</button>`
            : `<button type="button" class="btn btn-success btn-sm" data-action="publish" data-id="${quiz.id}" ${questions.length ? "" : "disabled title=\"Add a question first\""}><i class="bi bi-send me-1"></i>Publish</button>`;

        const exportBtn = canExportResults()
            ? `<button type="button" class="btn btn-outline-primary btn-sm" data-action="export-results" data-id="${quiz.id}"><i class="bi bi-download me-1"></i>Export results</button>`
            : "";

        return `
            <div class="panel-card p-3 p-md-4">
                <div class="d-flex flex-wrap justify-content-between align-items-start gap-2 mb-2">
                    <div>
                        <div class="d-flex flex-wrap align-items-center gap-2 mb-1">
                            <h5 class="fw-bold mb-0">${esc(quiz.title)}</h5>
                            <span class="badge ${status.badge}">${status.label}</span>
                            <span class="badge bg-light text-dark border">Max ${quiz.maxAttempts} attempt${quiz.maxAttempts === 1 ? "" : "s"}</span>
                            ${quiz.shuffleQuestions ? `<span class="badge bg-light text-dark border">Shuffled</span>` : ""}
                        </div>
                        ${quiz.instructions ? `<p class="text-muted mb-2 text-prewrap">${esc(quiz.instructions)}</p>` : ""}
                        ${quizMeta(quiz)}
                    </div>
                    <div class="d-flex flex-wrap gap-2">
                        ${publishBtn}
                        ${exportBtn}
                        <button type="button" class="btn btn-outline-secondary btn-sm" data-action="edit-quiz" data-id="${quiz.id}"><i class="bi bi-pencil me-1"></i>Edit</button>
                        <button type="button" class="btn btn-outline-danger btn-sm" data-action="delete-quiz" data-id="${quiz.id}"><i class="bi bi-trash me-1"></i>Delete</button>
                    </div>
                </div>
                <details ${questions.length ? "" : "open"}>
                    <summary class="fw-semibold small text-primary mb-2">Questions (${questions.length})</summary>
                    <div class="mt-2">
                        ${questionsHtml}
                        <button type="button" class="btn btn-outline-primary btn-sm mt-1" data-action="add-question" data-quiz-id="${quiz.id}">
                            <i class="bi bi-plus-lg me-1"></i>Add question
                        </button>
                    </div>
                </details>
            </div>
        `;
    }

    // ------------------------------------------------------------- quiz form

    newQuizBtn.addEventListener("click", () => openQuizModal(null));

    function openQuizModal(quiz) {
        quizForm.reset();
        quizForm.classList.remove("was-validated");
        quizModalLabel.textContent = quiz ? "Edit Quiz" : "New Quiz";
        quizIdInput.value = quiz ? String(quiz.id) : "";
        quizTitleInput.value = quiz ? quiz.title : "";
        quizInstructionsInput.value = quiz ? quiz.instructions || "" : "";
        quizOpensAtInput.value = quiz ? Q.toLocalInput(quiz.opensAt) : "";
        quizClosesAtInput.value = quiz ? Q.toLocalInput(quiz.closesAt) : "";
        quizTimeLimitInput.value = quiz && quiz.timeLimitMinutes ? String(quiz.timeLimitMinutes) : "";
        quizMaxAttemptsInput.value = quiz ? String(quiz.maxAttempts) : "1";
        quizShuffleInput.checked = Boolean(quiz && quiz.shuffleQuestions);
        quizModal.show();
    }

    quizForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!quizForm.checkValidity()) {
            quizForm.classList.add("was-validated");
            return;
        }
        const opensAt = Q.fromLocalInput(quizOpensAtInput.value);
        const closesAt = Q.fromLocalInput(quizClosesAtInput.value);
        if (opensAt && closesAt && new Date(closesAt) <= new Date(opensAt)) {
            api.showToast("The closing time must be after the opening time.", "warning");
            return;
        }

        const id = quizIdInput.value;
        const payload = {
            title: quizTitleInput.value.trim(),
            instructions: quizInstructionsInput.value.trim() || null,
            opensAt,
            closesAt,
            timeLimitMinutes: quizTimeLimitInput.value ? Number(quizTimeLimitInput.value) : null,
            maxAttempts: Number(quizMaxAttemptsInput.value || 1),
            shuffleQuestions: quizShuffleInput.checked
        };

        const submitBtn = quizForm.querySelector('button[type="submit"]');
        submitBtn.disabled = true;
        try {
            if (id) {
                await api.apiFetch(`/api/quizzes/${id}`, { method: "PUT", body: payload });
                api.showToast("Quiz updated.", "success");
            } else {
                await api.apiFetch(`/api/courses/${selectedCourseId}/quizzes`, { method: "POST", body: payload });
                api.showToast("Quiz created. Now add some questions.", "success");
            }
            quizModal.hide();
            await loadQuizzes();
        } catch (_err) {
            // Toast shown by apiFetch
        } finally {
            submitBtn.disabled = false;
        }
    });

    // --------------------------------------------------------- question form

    /** Option rows for the current type; TRUE_FALSE has fixed True/False rows. */
    function renderOptionRows(options) {
        const type = questionTypeInput.value;
        const fixed = type === "TRUE_FALSE";
        const inputType = type === "MULTIPLE_CHOICE" ? "checkbox" : "radio";

        optionsHint.textContent = type === "MULTIPLE_CHOICE"
            ? "Tick every correct answer."
            : "Select the one correct answer.";
        addOptionBtn.classList.toggle("d-none", fixed);

        optionsEditor.innerHTML = options.map((opt, i) => `
            <div class="input-group option-row">
                <div class="input-group-text">
                    <input class="form-check-input mt-0 option-correct" type="${inputType}" name="optionCorrect"
                           aria-label="Correct answer" ${opt.correct ? "checked" : ""}>
                </div>
                <input type="text" class="form-control option-text" placeholder="Option ${i + 1}"
                       value="${esc(opt.text)}" ${fixed ? "readonly" : ""} required>
                ${fixed ? "" : `<button type="button" class="btn btn-outline-danger remove-option-btn" title="Remove option" ${options.length <= 2 ? "disabled" : ""}><i class="bi bi-x-lg"></i></button>`}
            </div>
        `).join("");
    }

    function readOptionRows() {
        return Array.from(optionsEditor.querySelectorAll(".option-row")).map((row) => ({
            text: row.querySelector(".option-text").value,
            correct: row.querySelector(".option-correct").checked
        }));
    }

    function defaultOptionsFor(type) {
        if (type === "TRUE_FALSE") {
            return [{ text: "True", correct: true }, { text: "False", correct: false }];
        }
        return [{ text: "", correct: true }, { text: "", correct: false }, { text: "", correct: false }];
    }

    questionTypeInput.addEventListener("change", () => {
        const type = questionTypeInput.value;
        if (type === "TRUE_FALSE") {
            renderOptionRows(defaultOptionsFor(type));
            return;
        }
        let options = readOptionRows();
        const wasTrueFalse = options.length === 2 && options[0].text === "True" && options[1].text === "False";
        if (wasTrueFalse) {
            options = defaultOptionsFor(type);
        }
        if (type === "SINGLE_CHOICE") {
            const firstCorrect = options.findIndex((o) => o.correct);
            options = options.map((o, i) => ({ ...o, correct: i === (firstCorrect >= 0 ? firstCorrect : 0) }));
        }
        renderOptionRows(options);
    });

    addOptionBtn.addEventListener("click", () => {
        const options = readOptionRows();
        options.push({ text: "", correct: false });
        renderOptionRows(options);
        const inputs = optionsEditor.querySelectorAll(".option-text");
        inputs[inputs.length - 1].focus();
    });

    optionsEditor.addEventListener("click", (e) => {
        const removeBtn = e.target.closest(".remove-option-btn");
        if (!removeBtn) {
            return;
        }
        const rows = Array.from(optionsEditor.querySelectorAll(".option-row"));
        const index = rows.indexOf(removeBtn.closest(".option-row"));
        const options = readOptionRows().filter((_o, i) => i !== index);
        if (questionTypeInput.value === "SINGLE_CHOICE" && !options.some((o) => o.correct) && options.length) {
            options[0].correct = true;
        }
        renderOptionRows(options);
    });

    function openQuestionModal(quizId, question) {
        questionForm.reset();
        questionForm.classList.remove("was-validated");
        questionModalLabel.textContent = question ? "Edit Question" : "Add Question";
        questionQuizIdInput.value = String(quizId);
        questionIdInput.value = question ? String(question.id) : "";
        questionTextInput.value = question ? question.text : "";
        questionTypeInput.value = question ? question.type : "SINGLE_CHOICE";
        questionMarksInput.value = question ? String(question.marks) : "1";
        renderOptionRows(question
            ? question.options.map((o) => ({ text: o.text, correct: o.correct }))
            : defaultOptionsFor(questionTypeInput.value));
        questionModal.show();
    }

    questionForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!questionForm.checkValidity()) {
            questionForm.classList.add("was-validated");
            return;
        }
        const type = questionTypeInput.value;
        const options = readOptionRows().map((o, i) => ({ text: o.text.trim(), correct: o.correct, position: i + 1 }));
        const correctCount = options.filter((o) => o.correct).length;

        if (options.some((o) => !o.text)) {
            api.showToast("Every option needs some text.", "warning");
            return;
        }
        if (type !== "MULTIPLE_CHOICE" && correctCount !== 1) {
            api.showToast("Select exactly one correct answer.", "warning");
            return;
        }
        if (type === "MULTIPLE_CHOICE" && correctCount < 1) {
            api.showToast("Tick at least one correct answer.", "warning");
            return;
        }

        const quizId = questionQuizIdInput.value;
        const questionId = questionIdInput.value;
        const payload = {
            text: questionTextInput.value.trim(),
            type,
            marks: Number(questionMarksInput.value),
            options
        };

        const submitBtn = questionForm.querySelector('button[type="submit"]');
        submitBtn.disabled = true;
        try {
            if (questionId) {
                await api.apiFetch(`/api/questions/${questionId}`, { method: "PUT", body: payload });
                api.showToast("Question updated.", "success");
            } else {
                await api.apiFetch(`/api/quizzes/${quizId}/questions`, { method: "POST", body: payload });
                api.showToast("Question added.", "success");
            }
            questionModal.hide();
            await loadQuizzes();
        } catch (_err) {
            // Toast shown by apiFetch
        } finally {
            submitBtn.disabled = false;
        }
    });

    // --------------------------------------------------------- export results

    function canExportResults() {
        if (isAdmin) {
            return true;
        }
        if (!isTeacher) {
            return false;
        }
        const course = EduCoreCourses.findCourse(selectedCourseId);
        return Boolean(course && user && course.teacherId === user.id);
    }

    function csvCell(value) {
        const str = value === null || value === undefined ? "" : String(value);
        if (/[",\r\n]/.test(str)) {
            return `"${str.replace(/"/g, '""')}"`;
        }
        return str;
    }

    function buildCsvFilename(quizTitle) {
        const safeTitle = (quizTitle || "quiz").trim().replace(/[\\/:*?"<>|]/g, "_") || "quiz";
        return `${safeTitle}-results.csv`;
    }

    async function exportQuizResults(quiz, btn) {
        if (!quiz) {
            return;
        }
        btn.disabled = true;
        try {
            const attempts = (await api.apiFetch(`/api/quizzes/${quiz.id}/attempts`)) || [];
            if (!attempts.length) {
                api.showToast("No attempts yet", "info");
                return;
            }

            const header = ["Student name", "Student email", "Attempt number", "Score", "Max score", "Submitted at"];
            const rows = attempts.map((a) => [
                a.studentName ?? "",
                a.studentEmail ?? "",
                a.attemptNumber ?? "",
                a.score ?? "",
                a.totalMarks ?? quiz.totalMarks ?? "",
                a.submittedAt ?? ""
            ]);

            const csv = [header, ...rows]
                .map((row) => row.map(csvCell).join(","))
                .join("\r\n");

            const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
            const url = URL.createObjectURL(blob);
            const link = document.createElement("a");
            link.href = url;
            link.download = buildCsvFilename(quiz.title);
            document.body.appendChild(link);
            link.click();
            document.body.removeChild(link);
            URL.revokeObjectURL(url);
        } catch (_err) {
            // Toast shown by apiFetch
        } finally {
            btn.disabled = false;
        }
    }

    // --------------------------------------------------------------- actions

    quizList.addEventListener("click", async (e) => {
        const btn = e.target.closest("button[data-action]");
        if (!btn) {
            return;
        }
        const action = btn.dataset.action;
        const id = Number(btn.dataset.id);
        const quiz = quizzesCache.find((item) => item.id === (Number(btn.dataset.quizId) || id));

        try {
            if (action === "add-question") {
                openQuestionModal(Number(btn.dataset.quizId), null);
            } else if (action === "edit-question") {
                const question = quiz && (quiz.questions || []).find((q) => q.id === id);
                if (question) {
                    openQuestionModal(quiz.id, question);
                }
            } else if (action === "delete-question") {
                if (!window.confirm("Delete this question?")) {
                    return;
                }
                await api.apiFetch(`/api/questions/${id}`, { method: "DELETE" });
                api.showToast("Question deleted.", "info");
                await loadQuizzes();
            } else if (action === "edit-quiz") {
                openQuizModal(quiz);
            } else if (action === "delete-quiz") {
                if (!window.confirm("Delete this quiz and all of its questions?")) {
                    return;
                }
                await api.apiFetch(`/api/quizzes/${id}`, { method: "DELETE" });
                api.showToast("Quiz deleted.", "info");
                await loadQuizzes();
            } else if (action === "publish" || action === "unpublish") {
                const publish = action === "publish";
                btn.disabled = true;
                await api.apiFetch(`/api/quizzes/${id}/publish?published=${publish}`, { method: "PATCH" });
                api.showToast(publish ? "Quiz published and students notified." : "Quiz unpublished.", "success");
                await loadQuizzes();
            } else if (action === "export-results") {
                await exportQuizResults(quiz, btn);
            }
        } catch (_err) {
            btn.disabled = false;
            // Toast shown by apiFetch
        }
    });

    async function init() {
        selectedCourseId = await EduCoreCourses.bindCourseSelect(courseSelect, (courseId) => {
            selectedCourseId = courseId;
            loadQuizzes();
        });
        if (!selectedCourseId) {
            newQuizBtn.classList.add("d-none");
        }
        await loadQuizzes();
    }

    init();
})();
