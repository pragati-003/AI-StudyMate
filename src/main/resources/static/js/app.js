(() => {
    "use strict";

    const MAX_FILE_BYTES = 512 * 1024;
    const MAX_TITLE_CHARS = 255;
    const MIN_CONTENT_CHARS = 20;
    const MAX_CONTENT_CHARS = 50000;

    const state = {
        activeNoteId: null,
        activeTitle: "",
        activeContent: "",
        activeSummary: "",
        flashcards: [],
        currentIndex: 0,
        isFlipped: false,
        isSaved: false,
        isBusy: false
    };

    const el = {
        statusBanner: document.getElementById("status-banner"),
        statusSpinner: document.getElementById("status-spinner"),
        statusMessage: document.getElementById("status-message"),
        statusDismiss: document.getElementById("status-dismiss"),

        studyForm: document.getElementById("study-form"),
        topicTitle: document.getElementById("topic-title"),
        notesContent: document.getElementById("notes-content"),
        charCount: document.getElementById("char-count"),
        txtFileInput: document.getElementById("txt-file-input"),
        uploadBtn: document.getElementById("upload-btn"),
        fileInfo: document.getElementById("file-info"),
        clearFormBtn: document.getElementById("clear-form-btn"),
        generateBtn: document.getElementById("generate-btn"),
        generateBtnSpinner: document.getElementById("generate-btn-spinner"),
        generateBtnText: document.getElementById("generate-btn-text"),

        savedCount: document.getElementById("saved-count"),
        refreshNotesBtn: document.getElementById("refresh-notes-btn"),
        savedLoading: document.getElementById("saved-loading"),
        savedEmpty: document.getElementById("saved-empty"),
        savedNotesList: document.getElementById("saved-notes-list"),

        viewerEmpty: document.getElementById("viewer-empty"),
        studyWorkspace: document.getElementById("study-workspace"),
        viewerTitle: document.getElementById("viewer-title"),
        draftBadge: document.getElementById("draft-badge"),
        saveBtn: document.getElementById("save-btn"),
        saveBtnSpinner: document.getElementById("save-btn-spinner"),
        saveBtnText: document.getElementById("save-btn-text"),
        summaryText: document.getElementById("summary-text"),

        cardSideBadge: document.getElementById("card-side-badge"),
        cardCounter: document.getElementById("card-counter"),
        cardProgressFill: document.getElementById("card-progress-fill"),
        flashcardCard: document.getElementById("flashcard-card"),
        cardQuestion: document.getElementById("card-question"),
        cardAnswer: document.getElementById("card-answer"),
        prevCardBtn: document.getElementById("prev-card-btn"),
        flipCardBtn: document.getElementById("flip-card-btn"),
        nextCardBtn: document.getElementById("next-card-btn")
    };

    function init() {
        bindEvents();
        updateCharCount();
        loadSavedNotes();
    }

    function bindEvents() {
        el.statusDismiss.addEventListener("click", hideStatus);
        el.notesContent.addEventListener("input", updateCharCount);

        el.uploadBtn.addEventListener("click", () => el.txtFileInput.click());
        el.txtFileInput.addEventListener("change", handleFileUpload);
        el.clearFormBtn.addEventListener("click", clearForm);

        el.studyForm.addEventListener("submit", handleGenerate);
        el.saveBtn.addEventListener("click", handleSave);
        el.refreshNotesBtn.addEventListener("click", loadSavedNotes);

        el.flashcardCard.addEventListener("click", toggleFlip);
        el.flashcardCard.addEventListener("keydown", (event) => {
            if (event.key === "Enter" || event.key === " ") {
                event.preventDefault();
                toggleFlip();
            }
        });
        el.flipCardBtn.addEventListener("click", toggleFlip);
        el.prevCardBtn.addEventListener("click", () => navigateCard(-1));
        el.nextCardBtn.addEventListener("click", () => navigateCard(1));
    }

    function updateCharCount() {
        const len = el.notesContent.value.length;
        el.charCount.textContent = `${len.toLocaleString()} chars`;
    }

    function handleFileUpload(event) {
        const file = event.target.files?.[0];
        if (!file) {
            return;
        }

        const isTxt = file.name.toLowerCase().endsWith(".txt") || file.type === "text/plain";
        if (!isTxt) {
            showStatus("error", "Please select a valid .txt file.");
            el.txtFileInput.value = "";
            return;
        }

        if (file.size === 0) {
            showStatus("error", "The selected .txt file is empty.");
            el.txtFileInput.value = "";
            return;
        }

        if (file.size > MAX_FILE_BYTES) {
            showStatus("error", "The selected .txt file is too large (maximum 512 KB).");
            el.txtFileInput.value = "";
            return;
        }

        const reader = new FileReader();
        reader.onload = () => {
            const text = typeof reader.result === "string" ? reader.result : "";
            if (!text.trim()) {
                showStatus("error", "The selected .txt file does not contain readable text.");
                return;
            }
            el.notesContent.value = text;
            updateCharCount();
            if (!el.topicTitle.value.trim()) {
                el.topicTitle.value = file.name.replace(/\.txt$/i, "").slice(0, 255);
            }
            el.fileInfo.textContent = `Loaded file: ${file.name}`;
            el.fileInfo.classList.remove("hidden");
            showStatus("success", `Loaded "${file.name}" into the study notes box.`);
        };
        reader.onerror = () => {
            showStatus("error", "Could not read the selected file. Please try again.");
        };
        reader.readAsText(file);
    }

    function clearForm() {
        el.topicTitle.value = "";
        el.notesContent.value = "";
        el.txtFileInput.value = "";
        el.fileInfo.textContent = "";
        el.fileInfo.classList.add("hidden");
        updateCharCount();
        hideStatus();
    }

    async function handleGenerate(event) {
        event.preventDefault();
        if (state.isBusy) {
            return;
        }

        const title = el.topicTitle.value.trim();
        const content = el.notesContent.value.trim();

        if (!title) {
            showStatus("error", "Please enter a topic title before generating.");
            el.topicTitle.focus();
            return;
        }

        if (title.length > MAX_TITLE_CHARS) {
            showStatus("error", `Topic title must not exceed ${MAX_TITLE_CHARS} characters.`);
            el.topicTitle.focus();
            return;
        }

        if (content.length < MIN_CONTENT_CHARS) {
            showStatus("error", `Please enter at least ${MIN_CONTENT_CHARS} characters of study notes.`);
            el.notesContent.focus();
            return;
        }

        if (content.length > MAX_CONTENT_CHARS) {
            showStatus("error", `Study notes must not exceed ${MAX_CONTENT_CHARS.toLocaleString()} characters.`);
            el.notesContent.focus();
            return;
        }

        setGeneratingState(true);
        showStatus("loading", "Generating concise summary and 10 flashcards with Google Gemini...");

        try {
            const response = await fetch("/api/study/generate", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ title, content })
            });

            const payload = await parseJsonSafely(response);
            if (!response.ok) {
                throw new Error(payload?.message || `Failed to generate study material (HTTP ${response.status}).`);
            }

            if (!payload || !payload.summary || !Array.isArray(payload.flashcards) || payload.flashcards.length !== 10) {
                throw new Error("Received an invalid study material response from the server.");
            }

            state.activeNoteId = null;
            state.activeTitle = payload.title || title;
            state.activeContent = content;
            state.activeSummary = payload.summary;
            state.flashcards = payload.flashcards;
            state.currentIndex = 0;
            state.isFlipped = false;
            state.isSaved = false;

            renderStudyWorkspace();
            highlightSavedSelection();
            showStatus("success", "Study summary and 10 flashcards generated! Review them and click Save Study Material if you want to keep them.");
        } catch (err) {
            showStatus("error", err.message || "An unexpected error occurred while generating study material.");
        } finally {
            setGeneratingState(false);
        }
    }

    async function handleSave() {
        if (state.isBusy || state.isSaved || state.flashcards.length !== 10) {
            return;
        }

        setSavingState(true);
        showStatus("loading", "Saving study material to database...");

        try {
            const response = await fetch("/api/notes", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    title: state.activeTitle,
                    content: state.activeContent,
                    summary: state.activeSummary,
                    flashcards: state.flashcards.map((card) => ({
                        question: card.question,
                        answer: card.answer
                    }))
                })
            });

            const saved = await parseJsonSafely(response);
            if (!response.ok) {
                throw new Error(saved?.message || `Failed to save study material (HTTP ${response.status}).`);
            }

            state.activeNoteId = saved.id;
            state.flashcards = saved.flashcards || state.flashcards;
            state.isSaved = true;

            renderStudyWorkspace();
            await loadSavedNotes(false);
            showStatus("success", `Saved "${saved.title}" with 10 flashcards.`);
        } catch (err) {
            showStatus("error", err.message || "Could not save study material.");
        } finally {
            setSavingState(false);
        }
    }

    async function loadSavedNotes(showErrorBanner = true) {
        el.savedLoading.classList.remove("hidden");
        try {
            const response = await fetch("/api/notes");
            const notes = await parseJsonSafely(response);
            if (!response.ok) {
                throw new Error(notes?.message || "Failed to load saved study materials.");
            }
            renderSavedNotesList(Array.isArray(notes) ? notes : []);
        } catch (err) {
            if (showErrorBanner) {
                showStatus("error", err.message || "Could not load saved study materials.");
            }
        } finally {
            el.savedLoading.classList.add("hidden");
        }
    }

    async function viewSavedNote(id) {
        if (state.isBusy) {
            return;
        }

        state.isBusy = true;
        showStatus("loading", "Loading saved study material...");
        try {
            const response = await fetch(`/api/notes/${id}`);
            const note = await parseJsonSafely(response);
            if (!response.ok) {
                throw new Error(note?.message || "Could not retrieve the selected study note.");
            }

            state.activeNoteId = note.id;
            state.activeTitle = note.title;
            state.activeContent = note.content;
            state.activeSummary = note.summary;
            state.flashcards = Array.isArray(note.flashcards) ? note.flashcards : [];
            state.currentIndex = 0;
            state.isFlipped = false;
            state.isSaved = true;

            renderStudyWorkspace();
            highlightSavedSelection();
            hideStatus();
        } catch (err) {
            showStatus("error", err.message || "Failed to open saved study note.");
        } finally {
            state.isBusy = false;
        }
    }

    async function deleteSavedNote(id, title) {
        if (state.isBusy) {
            return;
        }

        const confirmed = window.confirm(`Delete "${title}" and all of its associated flashcards?`);
        if (!confirmed) {
            return;
        }

        state.isBusy = true;
        showStatus("loading", "Deleting study material...");
        try {
            const response = await fetch(`/api/notes/${id}`, { method: "DELETE" });
            if (!response.ok) {
                const payload = await parseJsonSafely(response);
                throw new Error(payload?.message || "Failed to delete study material.");
            }

            if (state.activeNoteId === id) {
                resetWorkspace();
            }

            await loadSavedNotes(false);
            showStatus("success", `Deleted "${title}".`);
        } catch (err) {
            showStatus("error", err.message || "Could not delete study material.");
        } finally {
            state.isBusy = false;
        }
    }

    function renderSavedNotesList(notes) {
        el.savedNotesList.innerHTML = "";
        el.savedCount.textContent = String(notes.length);

        if (notes.length === 0) {
            el.savedEmpty.classList.remove("hidden");
            return;
        }

        el.savedEmpty.classList.add("hidden");

        notes.forEach((note) => {
            const li = document.createElement("li");
            li.className = "saved-item";
            li.dataset.noteId = String(note.id);
            if (state.activeNoteId === note.id) {
                li.classList.add("active");
            }

            const top = document.createElement("div");
            top.className = "saved-item-top";

            const titleEl = document.createElement("h3");
            titleEl.className = "saved-item-title";
            titleEl.textContent = note.title;

            const dateEl = document.createElement("span");
            dateEl.className = "saved-item-date";
            dateEl.textContent = formatDate(note.createdAt);

            top.append(titleEl, dateEl);

            const summaryEl = document.createElement("p");
            summaryEl.className = "saved-item-summary";
            summaryEl.textContent = note.summary;

            const actionsRow = document.createElement("div");
            actionsRow.className = "saved-item-actions";

            const countPill = document.createElement("span");
            countPill.className = "count-badge";
            countPill.textContent = `${note.flashcardCount} cards`;

            const btns = document.createElement("div");
            btns.className = "saved-item-buttons";

            const viewBtn = document.createElement("button");
            viewBtn.type = "button";
            viewBtn.className = "btn btn-secondary btn-sm";
            viewBtn.textContent = "View";
            viewBtn.addEventListener("click", () => viewSavedNote(note.id));

            const deleteBtn = document.createElement("button");
            deleteBtn.type = "button";
            deleteBtn.className = "btn btn-danger-outline btn-sm";
            deleteBtn.textContent = "Delete";
            deleteBtn.addEventListener("click", () => deleteSavedNote(note.id, note.title));

            btns.append(viewBtn, deleteBtn);
            actionsRow.append(countPill, btns);

            li.append(top, summaryEl, actionsRow);
            el.savedNotesList.appendChild(li);
        });
    }

    function highlightSavedSelection() {
        const items = el.savedNotesList.querySelectorAll(".saved-item");
        items.forEach((item) => {
            const isMatch = state.activeNoteId !== null && item.dataset.noteId === String(state.activeNoteId);
            item.classList.toggle("active", isMatch);
        });
    }

    function renderStudyWorkspace() {
        if (!state.flashcards.length) {
            resetWorkspace();
            return;
        }

        el.viewerEmpty.classList.add("hidden");
        el.studyWorkspace.classList.remove("hidden");

        el.viewerTitle.textContent = state.activeTitle;
        el.summaryText.textContent = state.activeSummary;

        if (state.isSaved) {
            el.draftBadge.textContent = "Saved";
            el.draftBadge.className = "status-pill status-pill-saved";
            el.saveBtn.classList.add("hidden");
        } else {
            el.draftBadge.textContent = "Unsaved Draft";
            el.draftBadge.className = "status-pill status-pill-draft";
            el.saveBtn.classList.remove("hidden");
        }

        renderCurrentFlashcard();
    }

    function resetWorkspace() {
        state.activeNoteId = null;
        state.activeTitle = "";
        state.activeContent = "";
        state.activeSummary = "";
        state.flashcards = [];
        state.currentIndex = 0;
        state.isFlipped = false;
        state.isSaved = false;

        el.studyWorkspace.classList.add("hidden");
        el.viewerEmpty.classList.remove("hidden");
        highlightSavedSelection();
    }

    function renderCurrentFlashcard() {
        const total = state.flashcards.length;
        const card = state.flashcards[state.currentIndex];
        if (!card) {
            return;
        }

        el.cardQuestion.textContent = card.question;
        el.cardAnswer.textContent = card.answer;
        el.cardCounter.textContent = `${state.currentIndex + 1} / ${total}`;
        el.cardProgressFill.style.width = `${((state.currentIndex + 1) / total) * 100}%`;

        el.flashcardCard.classList.toggle("is-flipped", state.isFlipped);
        el.flashcardCard.setAttribute("aria-pressed", String(state.isFlipped));
        el.cardSideBadge.textContent = state.isFlipped ? "Answer" : "Question";

        el.prevCardBtn.disabled = state.currentIndex === 0;
        el.nextCardBtn.disabled = state.currentIndex >= total - 1;
    }

    function toggleFlip() {
        if (!state.flashcards.length) {
            return;
        }
        state.isFlipped = !state.isFlipped;
        renderCurrentFlashcard();
    }

    function navigateCard(delta) {
        const nextIndex = state.currentIndex + delta;
        if (nextIndex < 0 || nextIndex >= state.flashcards.length) {
            return;
        }
        state.currentIndex = nextIndex;
        state.isFlipped = false;
        renderCurrentFlashcard();
    }

    function setGeneratingState(isLoading) {
        state.isBusy = isLoading;
        el.generateBtn.disabled = isLoading;
        el.uploadBtn.disabled = isLoading;
        el.clearFormBtn.disabled = isLoading;
        el.saveBtn.disabled = isLoading;
        el.generateBtnSpinner.classList.toggle("hidden", !isLoading);
        el.generateBtnText.textContent = isLoading ? "Generating..." : "Generate Study Material";
    }

    function setSavingState(isSaving) {
        state.isBusy = isSaving;
        el.saveBtn.disabled = isSaving;
        el.generateBtn.disabled = isSaving;
        el.saveBtnSpinner.classList.toggle("hidden", !isSaving);
        el.saveBtnText.textContent = isSaving ? "Saving..." : "Save Study Material";
    }

    function showStatus(type, message) {
        el.statusBanner.className = `status-banner status-${type}`;
        el.statusSpinner.classList.toggle("hidden", type !== "loading");
        el.statusMessage.textContent = message;
        el.statusBanner.classList.remove("hidden");
    }

    function hideStatus() {
        el.statusBanner.classList.add("hidden");
        el.statusSpinner.classList.add("hidden");
        el.statusMessage.textContent = "";
    }

    async function parseJsonSafely(response) {
        const text = await response.text();
        if (!text) {
            return null;
        }
        try {
            return JSON.parse(text);
        } catch {
            return null;
        }
    }

    function formatDate(isoString) {
        if (!isoString) {
            return "";
        }
        const date = new Date(isoString);
        if (Number.isNaN(date.getTime())) {
            return "";
        }
        return date.toLocaleDateString(undefined, {
            month: "short",
            day: "numeric",
            year: "numeric"
        });
    }

    document.addEventListener("DOMContentLoaded", init);
})();
