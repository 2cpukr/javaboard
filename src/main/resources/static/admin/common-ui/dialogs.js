"use strict";

// Dialog behavior shared by admin pages. Buttons marked data-close close their dialog. A form dialog (editor, loaded, open)
// with changes that are not saved asks before it closes, by those buttons or by Esc, or before the page is left, and says
// so in its [data-unsaved]; adminDialogs.close(dialog, button) closes one the same way from a script (asking by that
// button) and resolves to whether it did.
// A dialog that a script of its own fills and saves is one of them too: adminDialogs.open(dialog) opens it once its form is
// filled (never showModal(), which would lose what is typed at the next Esc: AdminDialogRulesTest), watch(dialog, state)
// starts over from what one already open holds now (state() as one text, when it is not its form), outdated(dialog) has the
// page loaded again when it is closed (part of it was saved; reloads(dialog) tells whether it will be), and finish(dialog, message, url) loads it again (or goes to
// url) once it is saved.
// adminDialogs.readFor(button, read) reads for a pressed button what its dialog is to show: undefined when another one was
// pressed, or a dialog opened or closed, before the answer came.
// adminDialogs.confirmEach({...}) wires row buttons (data-id and a name attribute) that open a confirm dialog;
// confirming runs action(id), then reloads the page with doneMessage(name) in the header notice. The dialog says whom it
// is about in name, or in what opening(button) fills. With typed (an input, for steps that cannot be undone),
// confirm stays off until something is typed there, and action(id, text) gets it for the server to compare.
// Without typed it is not in the middle of the window but a small box by the pressed button, like askBox (site-ui/ask-box.js),
// unless middle says so: for one that holds what is read or copied for a while, not only a question.
// adminDialogs.ask(dialog, button, confirm) opens such a dialog (admin/dialogs :: confirmActions) that way.
// adminDialogs.editor({...}) runs one form dialog for adding (createButton) and changing (editButtons, whose data-*
// attributes fill the form): fill(fields, data) gets null data when adding, save(id, fields) gets a null id when
// adding, and doneMessage(fields, adding, saved) (saved: what save resolved to) is shown after the page reloads. Fields
// named in readonlyWhenEditing are read-only while changing (e.g. a code fixed once created). It returns
// open(button, change, pressed), which opens it as that edit button would, with what change(data) makes of its data (without
// an id that is adding one like it), dimming pressed meanwhile; without a button change(null, page) gives what to add. Called while the dialog is open it goes on with that row in
// it, whatever was not saved of the one before (adminDialogs.unsaved(dialog) tells): ask first.
// For a change the page is read from the server again as the dialog opens, and the button's data-* are those of the answer:
// the list on the screen may be older (another tab, the browser's Back). A list that turned out older is loaded again once
// the dialog is left. They are read once more before saving: what was saved meanwhile is not saved over
// (adminApi.requireSame), so the data-* must hold all that the dialog changes, and nothing that changes by itself. With
// fresh the page is read for adding too; fill(fields, data, page) gets it.
// With stays(saved, page), saving leaves the dialog open and a toast at its button tells doneMessage: from then on it changes
// what was saved, and 닫기 (or Esc) reloads the page at the row saved. stays does what the page itself has to do about it
// (page: the one of now, null when it could not be read); save resolves to its id.
// Until both are done the dialog takes no changes: one made then would be neither sent nor told of as not saved.
// adminDialogs.page(box, state) and adminDialogs.stay(box, {...}) are the same for a form that is a page of its own
// (popup-edit.html): box holds its buttons, a [data-close] link to the list and [data-unsaved], and state() is all that
// is filled in, as one text. adminDialogs.saved(box) says whether it was saved here and not changed since, unsaved(box)
// whether it holds what is not saved, and tell(box) looks at it again after a change that no event told of.
// adminDialogs.leaving({ unsaved, question, save, kept }) asks over what a page holds unsaved, by the pressed link, before one
// leads away: save it and go, go without, or stay. save resolves to what the next page says, or to "" when it was not
// saved (and then the page stays); kept: that is in forms which outlive a reload by the page itself. It returns mayLeave(button), the same question before the page itself puts it away.
// Only closing or reloading the tab is left to the browser's own warning. adminDialogs.page(box, state, save) does so too.
// adminDialogs.confirmDelete({ buttons, action, doneMessage }) is confirmEach with the screen's standard delete
// dialog (#delete-dialog with #delete-name, #delete-errors and #delete-confirm; the row button's data-name).
// adminDialogs.loaded({...}) runs a form dialog for one row's settings read from the server: a row button (data-id,
// data-name) runs load(id), fill(fields, data, name) shows it (and the title), and submitting runs save(id, fields), unless
// load(id) now answers something else; the dialog stays open, filled with what load(id) answers then, and doneMessage(name)
// is told beside the button, and the page is not loaded again.
// adminDialogs.goOn(dialog, { submit, failed, save, after, message }) saves a dialog filled by a script of its own that way:
// it goes on with what was saved (save resolves to { id } of the row the list is to show).
// Of rows pressed one after the other while the server has not answered, only the last one's dialog opens.
// adminDialogs.fromAddress(prefix, open) runs open(rest) when another screen linked here with #<prefix><rest> to open a
// dialog at once. The mark is taken off the address first, so the reload after saving does not open it again; an
// administrator who may only look gets no dialog.
(() => {
    /**
     * The forms being filled in, by the box with their buttons (a dialog while it is open): state() is what one holds
     * now, kept what is stored of it, and done what the list is to show once it was saved here and is left ({ row, reload }).
     */
    const watched = new Map();

    /** Every field as it stands, in one text to compare. */
    const stateOf = form => JSON.stringify([...form.elements].filter(field => field.matches("input, select, textarea")
        && (field.type !== "file" || field.value)).map(field => ["checkbox", "radio"].includes(field.type) ? field.checked : field.value));

    function watch(box, state) {
        watched.set(box, { state, kept: state(), done: null });
        tell(box);
    }

    function open(dialog) {
        const form = dialog.querySelector("form");
        watch(dialog, () => stateOf(form));
        if (!dialog.open) {
            dialog.showModal();
            if (document.activeElement.readOnly) {
                form.querySelector(":read-write")?.focus(); // The first box to write in, not one that only shows.
            }
        }
    }

    function outdated(dialog) {
        if (watched.has(dialog)) {
            watched.get(dialog).outdated = true;
        }
    }

    const reloads = dialog => Boolean(watched.get(dialog)?.done?.reload || watched.get(dialog)?.outdated);

    function finish(dialog, message, url = null) {
        watched.delete(dialog); // What it holds is stored: nothing to ask about.
        if (url) {
            window.adminNotice.goWith(url, message);
        } else {
            window.adminNotice.reloadWith(message);
        }
    }

    const unsaved = box => watched.has(box) && watched.get(box).state() !== watched.get(box).kept;
    const saved = box => Boolean(watched.get(box)?.done) && !unsaved(box);

    /** "아직 저장 안 됨" beside the buttons of a form that is not as it is stored. That it was saved, a toast tells (stay). */
    function tell(box) {
        const note = box.querySelector("[data-unsaved]");
        const changed = unsaved(box);
        const text = changed ? "아직 저장 안 됨" : "";
        if (note && note.textContent !== text) {
            note.textContent = text;
        }
    }

    for (const type of ["input", "change"]) {
        document.addEventListener(type, () => watched.forEach((form, box) => tell(box)));
    }

    // What asks before a link leads away: a page's own form or choices, and whatever dialog is open over it.
    const holders = [{ unsaved: () => [...watched.keys()].some(box => box.matches("dialog[open]") && unsaved(box)),
        question: () => "저장하지 않고 이동할까요?", save: null }];
    let going = false; // Asked and answered: the browser need not ask again.
    let asking = false;

    // Reloading or closing the tab: only the browser can ask then, in its own words.
    window.addEventListener("beforeunload", event => {
        if (!going && holders.some(holder => holder.unsaved())) {
            event.preventDefault();
        }
    });
    window.addEventListener("pageshow", () => { going = false; });
    // Something else of the page was saved: what comes back by itself after that is not asked about (site-ui/stored-forms.js).
    window.addEventListener("javaboard:reload", () => {
        going ||= holders.every(holder => holder.kept || !holder.unsaved());
    });
    // Shown again on Back as it was left, with something unsaved: it stays (site-ui/stored-forms.js).
    window.addEventListener("javaboard:reopen", event => {
        if (holders.some(holder => holder.unsaved())) {
            event.preventDefault();
        }
    });

    /** Asks about what one holds; resolves to null to stay, else to what the next page says ("" for nothing). */
    async function askToLeave({ unsaved: holds, question, save }, button) {
        if (!holds()) {
            return "";
        }
        const answer = await window.askBox(button, question(), {
            note: "아직 저장하지 않았습니다.",
            answers: [{ label: "계속 고치기", answer: "stay" }, { label: "저장 안 함", answer: "drop" },
                ...(save ? [{ label: "저장하고 이동", answer: "save" }] : [])]
        });
        return answer === "save" ? await save() || null : answer === "drop" ? "" : null;
    }

    async function leaveBy(event, button, go) {
        const holder = holders.find(one => one.unsaved());
        if (event.defaultPrevented || going || !holder) {
            return;
        }
        event.preventDefault();
        if (asking) {
            return;
        }
        asking = true;
        try {
            const message = await askToLeave(holder, button);
            if (message !== null) {
                going = true;
                go(message);
            }
        } finally {
            asking = false;
        }
    }

    document.addEventListener("click", event => {
        const link = event.target.closest?.("a[href]");
        const elsewhere = link && !link.hasAttribute("download") && ["", "_self"].includes(link.target)
            && link.protocol.startsWith("http")
            && !(link.href.includes("#") && link.href.split("#")[0] === window.location.href.split("#")[0]);
        if (elsewhere && event.button === 0 && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey) {
            leaveBy(event, link, message => window.adminNotice.goWith(link.href, message));
        }
    });

    // The forms with an address (logging out, a filter) lead away too; the others are sent by their scripts.
    document.addEventListener("submit", event => {
        if (event.target.hasAttribute("action") && ["", "_self"].includes(event.target.target)) {
            leaveBy(event, event.submitter ?? event.target, () => event.target.requestSubmit(event.submitter));
        }
    });

    function leaving(holder) {
        holders.push(holder);
        return async button => await askToLeave(holder, button) !== null;
    }

    const mayGo = async (box, button) => !unsaved(box)
        || await window.askBox(button, "저장하지 않은 내용이 있습니다. 저장하지 않고 닫을까요?");

    async function close(dialog, button = dialog.querySelector("[data-close]") ?? dialog) {
        const closes = await mayGo(dialog, button);
        if (closes) {
            dialog.close();
        }
        return closes;
    }

    for (const button of document.querySelectorAll("dialog [data-close]")) {
        button.addEventListener("click", () => close(button.closest("dialog"), button));
    }

    // Esc is taken at the key: once "cancel" was held back, the browser closes the dialog at the next Esc without asking.
    // The key goes to the page when nothing in the dialog has the focus.
    document.addEventListener("keydown", event => {
        if (event.key !== "Escape" || event.isComposing || event.defaultPrevented) {
            return;
        }
        const shown = document.querySelectorAll("dialog[open]");
        const dialog = event.target.closest("dialog") ?? (shown.length === 1 ? shown[0] : null);
        if (watched.has(dialog)) {
            event.preventDefault();
            close(dialog);
        }
    });

    // "cancel" alone comes from a phone's back button. Neither event bubbles.
    document.addEventListener("cancel", event => {
        if (unsaved(event.target)) {
            event.preventDefault();
            close(event.target);
        }
    }, true);
    document.addEventListener("close", ({ target }) => {
        const form = watched.get(target);
        watched.delete(target);
        if (form?.done) {
            tellList(form.done);
        } else if (form?.outdated) {
            window.adminNotice.reloadWith();
        }
    }, true);

    function page(box, state, save) {
        watch(box, state);
        leaving({ unsaved: () => unsaved(box), question: () => "바꾼 내용을 저장할까요?", save });
        const link = box.querySelector("[data-close]");
        link.addEventListener("click", async event => {
            const { done } = watched.get(box);
            if (!done && !unsaved(box)) {
                return; // A link like any other.
            }
            event.preventDefault();
            if (await mayGo(box, link)) {
                watched.delete(box);
                if (done) {
                    window.adminNotice.goWith(link.href, "", done.row); // What was saved was told already.
                } else {
                    window.location.assign(link.href);
                }
            }
        });
    }

    /** The list still shows it as it was, unless what was saved is not in it (reload: false). With message it tells of it too. */
    function tellList({ row, reload }, message = "") {
        if (reload) {
            window.adminNotice.reloadWith(message, row);
        } else if (message) {
            window.adminNotice.show(message);
        }
    }

    /**
     * Saves with save() and goes on with the form: after(saved) makes it the one of what was saved, and message(saved) is
     * told in a toast at submit, the button that saves (by the list when the form was left meanwhile). Resolves to that. What
     * the form holds once after() is done counts as saved: while it waits for something, nobody may write in the form (hold).
     * With held nobody could since save() began either: what the form's own scripts put in order meanwhile (a name typed but
     * not added yet) was sent too.
     */
    async function stay(box, { submit, save, after, message, held = false, reload = true }) {
        const form = watched.get(box);
        const sent = form.state();
        const stored = await save();
        const told = message(stored);
        const done = { row: stored?.id, reload };
        if (watched.get(box) !== form) {
            tellList(done, told); // Closed while it was on its way.
            return told;
        }
        const untouched = held || form.state() === sent; // Not written in meanwhile.
        Object.assign(form, { kept: sent, done });
        await after(stored);
        if (untouched) {
            form.kept = form.state(); // after() may have set fields.
        }
        tell(box);
        if (watched.get(box) === form) {
            window.adminNotice.show(told, submit);
        }
        return told;
    }

    let presses = 0;

    /** What read() resolves to; the button shows meanwhile that it is being read. */
    async function readFor(button, read) {
        const press = ++presses;
        const shown = document.querySelector("dialog[open]");
        button.classList.add("opacity-50");
        try {
            const answer = await read();
            return press === presses && document.querySelector("dialog[open]") === shown ? answer : undefined;
        } finally {
            button.classList.remove("opacity-50");
        }
    }

    /** Holds the dialog as it is; what it returns lets go of it, the focus back where it was. */
    function hold(dialog) {
        const focused = document.activeElement;
        const parts = [...dialog.children].filter(part => !part.inert);
        parts.forEach(part => { part.inert = true; });
        return () => {
            parts.forEach(part => { part.inert = false; });
            if (dialog.open && dialog.contains(focused) && !dialog.contains(document.activeElement)) {
                focused.focus();
            }
        };
    }

    /** The focus goes back to the button, which lost it while it was off. */
    function backTo(submit, dialog) {
        if (dialog.open && !dialog.contains(document.activeElement)) {
            submit.focus();
        }
    }

    /** stay() for a dialog, held meanwhile with its button off; failed(error) tells why it was not saved. */
    async function goOn(dialog, { submit, failed, ...steps }) {
        submit.disabled = true;
        const release = hold(dialog);
        try {
            await stay(dialog, { submit, held: true, ...steps });
        } catch (error) {
            release(); // The cursor goes to the box that was refused.
            failed(error);
        } finally {
            submit.disabled = false;
            release();
            backTo(submit, dialog);
        }
    }

    const asBox = new WeakSet();

    function ask(dialog, button, confirm) {
        if (!asBox.has(dialog)) {
            asBox.add(dialog);
            dialog.className = "ask-box has-note admin-ask";
            const cancel = confirm.parentElement.querySelector("[data-close]");
            confirm.parentElement.className = "ask-box-buttons";
            cancel.className = "ask-box-button ask-box-no";
            confirm.className = "ask-box-button ask-box-yes";
            dialog.addEventListener("click", event => {
                if (window.askBox.pressedOutside(dialog, event)) {
                    dialog.close();
                }
            });
        }
        dialog.showModal();
        dialog.addEventListener("close", window.askBox.beside(dialog, button, true), { once: true });
        confirm.focus({ preventScroll: true });
    }

    function confirmEach({ buttons, dialog, name = null, opening = null, nameKey, errors, confirm, action, doneMessage, typed = null,
                           middle = Boolean(typed) }) {
        let targetId = null;
        let targetName = null;
        const filled = () => typed.value.trim() !== "";
        if (typed) {
            typed.addEventListener("input", () => {
                confirm.disabled = !filled();
            });
        }
        for (const button of document.querySelectorAll(buttons)) {
            button.addEventListener("click", () => {
                if (button.disabled) {
                    return;
                }
                targetId = button.dataset.id;
                targetName = button.dataset[nameKey];
                if (name) {
                    name.textContent = targetName;
                }
                opening?.(button);
                errors.hidden = true;
                if (typed) {
                    typed.value = "";
                    confirm.disabled = true;
                }
                if (middle) {
                    dialog.showModal();
                } else {
                    ask(dialog, button, confirm);
                }
            });
        }
        confirm.addEventListener("click", async () => {
            if (!targetId || (typed && !filled())) {
                return;
            }
            confirm.disabled = true;
            try {
                await action(targetId, typed?.value.trim());
                window.adminNotice.reloadWith(doneMessage(targetName));
            } catch (error) {
                window.adminApi.showErrors(errors, error);
            } finally {
                confirm.disabled = typed ? !filled() : false;
            }
        });
    }

    function editor({ dialog, title, titles, createButton, editButtons, errors, submit, labels = {}, readonlyWhenEditing = [],
                      fill, save, doneMessage, stays = null, fresh = false }) {
        const form = dialog.querySelector("form");
        let targetId = null;
        let adding = true;
        let stored = null; // The data-* the form goes by: those of the row in it.

        function isFor(id) {
            targetId = id;
            title.textContent = id ? titles.edit : titles.create;
            for (const name of readonlyWhenEditing) {
                form.elements[name].readOnly = Boolean(id);
            }
        }

        /** Fills the form and opens it; the list is loaded again once the dialog is left when it is older, or another row was in it. */
        function show(data, page, older = false) {
            const another = dialog.open;
            form.reset();
            isFor(data?.id ?? null);
            adding = !targetId;
            fill(form.elements, data, page);
            errors.hidden = true;
            open(dialog);
            if (older || another) {
                outdated(dialog);
            }
        }

        /** The page as it is now; null when it could not be read. */
        async function read() {
            const page = await window.adminApi.pageNow();
            return page?.getElementById(dialog.id) ? page : null;
        }

        /** The row's data-* on a page; nothing when it is not there. */
        const dataOn = (page, id) =>
            page?.querySelector(`:is(${editButtons})[data-id="${CSS.escape(id)}"]`)?.dataset;

        /** Refuses to save over what was saved meanwhile. A row that is gone, or a page not to be read, the request tells of. */
        async function requireStored() {
            const now = targetId && dataOn(await read(), targetId);
            if (now) {
                window.adminApi.requireSame(stored, now, { dialog });
            }
        }

        /** Opens the dialog for the row of the edit button, or for adding when there is none (change(null, page): filled with that). */
        async function openFor(button, change = data => data, pressed = button) {
            if (!button && !fresh) {
                show(null, document);
                return;
            }
            const page = await readFor(pressed, read);
            if (!page) {
                if (page === null && dialog.open) {
                    window.adminApi.showErrors(errors, {}); // The notice is behind the dialog.
                } else if (page === null) {
                    window.adminNotice.show(window.adminApi.connectionError);
                }
                return;
            }
            const now = button && dataOn(page, button.dataset.id);
            if (button && !now) {
                window.adminNotice.reloadWith("그사이 목록에서 없어졌습니다. 목록을 새로 불러왔습니다.");
                return;
            }
            stored = now;
            show(change(now || null, page), page, Boolean(now) && JSON.stringify(now) !== JSON.stringify(button.dataset));
        }

        const create = createButton && document.querySelector(createButton);
        create?.addEventListener("click", () => openFor(null, undefined, create));
        for (const button of document.querySelectorAll(editButtons)) {
            button.addEventListener("click", () => openFor(button));
        }
        form.addEventListener("submit", async event => {
            event.preventDefault();
            submit.disabled = true;
            const send = async () => {
                await requireStored();
                return save(targetId, form.elements);
            };
            const message = saved => doneMessage(form.elements, adding, saved);
            const failed = error => window.adminApi.showErrors(errors, error, labels);
            try {
                await window.adminApi.uploaded(form);
                if (stays) {
                    await goOn(dialog, {
                        submit,
                        failed,
                        save: send,
                        message,
                        async after(saved) {
                            errors.hidden = true;
                            isFor(String(saved.id));
                            adding = false;
                            const page = await read();
                            stored = dataOn(page, targetId) ?? stored;
                            await stays(saved, page);
                        }
                    });
                } else {
                    finish(dialog, message(await send()));
                }
            } catch (error) {
                failed(error);
            } finally {
                submit.disabled = false;
                backTo(submit, dialog);
            }
        });
        return openFor;
    }

    function loaded({ buttons, dialog, errors, submit, labels = {}, load, fill, save, doneMessage }) {
        const form = dialog.querySelector("form");
        let shown = null; // The row in the dialog: { id, name, stored: what the form was filled from, as one text }.
        for (const button of document.querySelectorAll(buttons)) {
            button.addEventListener("click", async () => {
                const { id, name } = button.dataset;
                try {
                    const data = await readFor(button, () => load(id));
                    if (data === undefined) {
                        return;
                    }
                    shown = { id, name, stored: JSON.stringify(data) };
                    errors.hidden = true;
                    fill(form.elements, data, name);
                    open(dialog);
                } catch (error) {
                    window.adminNotice.failed(error);
                }
            });
        }
        form.addEventListener("submit", async event => {
            event.preventDefault();
            const row = shown;
            const { id, name } = row;
            await goOn(dialog, {
                submit,
                reload: false,
                failed: error => window.adminApi.showErrors(errors, error, labels),
                async save() {
                    window.adminApi.requireSame(row.stored, JSON.stringify(await load(id)), { dialog });
                    await save(id, form.elements);
                },
                message: () => doneMessage(name),
                async after() {
                    errors.hidden = true;
                    const data = await load(id).catch(() => null);
                    if (data) { // Without it the next save is refused, as if it had been changed elsewhere.
                        row.stored = JSON.stringify(data);
                        fill(form.elements, data, name);
                    }
                }
            });
        });
    }

    function confirmDelete({ buttons, action, doneMessage }) {
        confirmEach({
            buttons,
            dialog: document.querySelector("#delete-dialog"),
            name: document.querySelector("#delete-name"),
            nameKey: "name",
            errors: document.querySelector("#delete-errors"),
            confirm: document.querySelector("#delete-confirm"),
            action,
            doneMessage
        });
    }

    function fromAddress(prefix, open) {
        const hash = window.location.hash;
        if (!hash.startsWith("#" + prefix)) {
            return;
        }
        history.replaceState(null, "", window.location.pathname + window.location.search);
        if (!document.body.classList.contains("admin-read-only")) {
            open(hash.slice(prefix.length + 1));
        }
    }

    window.adminDialogs = { ask, confirmEach, confirmDelete, editor, loaded, open, watch, outdated, reloads, finish, readFor, close, page,
        leaving, stay, goOn, saved, unsaved, tell, fromAddress };
})();
