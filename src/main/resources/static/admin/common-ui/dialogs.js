"use strict";

// Dialog behavior shared by admin pages. Buttons marked data-close close their dialog. A form dialog (editor, loaded)
// with changes that are not saved asks before it closes, by those buttons or by Esc, or before the page is left, and says
// so in its [data-unsaved]; adminDialogs.close(dialog, button) closes one the same way from a script (asking by that
// button) and resolves to whether it did.
// adminDialogs.confirmEach({...}) wires row buttons (data-id and a name attribute) that open a confirm dialog;
// confirming runs action(id), then reloads the page with doneMessage(name) in the header notice. The dialog says whom it
// is about in name, or in what opening(button) fills. With typed (an input),
// confirm stays off until what is typed there matches the row button's data-confirm-text (for steps that cannot be
// undone).
// adminDialogs.editor({...}) runs one form dialog for adding (createButton) and changing (editButtons, whose data-*
// attributes fill the form): fill(fields, data) gets null data when adding, save(id, fields) gets a null id when
// adding, and doneMessage(fields, adding, saved) (saved: what save resolved to) is shown after the page reloads. Fields
// named in readonlyWhenEditing are read-only while changing (e.g. a code fixed once created). It returns
// open(button, change), which opens it as that edit button would, with what change(data) makes of its data; without an id
// that is adding one like it.
// With fresh, the page is read from the server again each time the dialog opens, and the button's data-* are those of the
// answer: the list on the screen may be older (another tab, the browser's Back), and saving would put that back.
// fill(fields, data, page) gets that page too. A list that turned out older is loaded again once the dialog is left.
// With stays(saved), saving leaves the dialog open: from then on it changes what was saved, and 닫기 (or Esc) reloads the
// page with the notice, at the row saved. stays does what the page itself has to do about it; save resolves to its id.
// Until both are done the dialog takes no changes: one made then would be neither sent nor told of as not saved.
// adminDialogs.page(box, state) and adminDialogs.stay(box, {...}) are the same for a form that is a page of its own
// (popup-edit.html): box holds its buttons, a [data-close] link to the list and [data-unsaved], and state() is all that
// is filled in, as one text. adminDialogs.saved(box) says whether it was saved here and not changed since, and
// adminDialogs.tell(box) looks at it again after a change that no event told of.
// adminDialogs.confirmDelete({ buttons, action, doneMessage }) is confirmEach with the screen's standard delete
// dialog (#delete-dialog with #delete-name, #delete-errors and #delete-confirm; the row button's data-name).
// adminDialogs.loaded({...}) runs a form dialog for one row's settings read from the server: a row button (data-id,
// data-name) runs load(id), fill(fields, data, name) shows it (and the title), and submitting runs save(id, fields);
// doneMessage(name) is shown without reloading the page.
// adminDialogs.fromAddress(prefix, open) runs open(rest) when another screen linked here with #<prefix><rest> to open a
// dialog at once. The mark is taken off the address first, so the reload after saving does not open it again; an
// administrator who may only look gets no dialog.
(() => {
    /**
     * The forms being filled in, by the box with their buttons (a dialog while it is open): state() is what one holds
     * now, kept what is stored of it, and done what the list is told once it was saved here and is left ({ message, row }).
     */
    const watched = new Map();

    /** Every field as it stands, in one text to compare. */
    const stateOf = form => JSON.stringify([...form.elements].filter(field => field.type !== "file" || field.value)
        .map(field => ["checkbox", "radio"].includes(field.type) ? field.checked : field.value));

    function watch(box, state) {
        watched.set(box, { state, kept: state(), done: null });
        tell(box);
    }

    function openForm(dialog, form) {
        watch(dialog, () => stateOf(form));
        dialog.showModal();
    }

    const unsaved = box => watched.has(box) && watched.get(box).state() !== watched.get(box).kept;
    const saved = box => Boolean(watched.get(box)?.done) && !unsaved(box);

    /** "아직 저장 안 됨" beside the buttons of a form that is not as it is stored; that it was saved when no line there ([data-says]) does. */
    function tell(box) {
        const note = box.querySelector("[data-unsaved]");
        const changed = unsaved(box);
        const text = changed ? "아직 저장 안 됨" : saved(box) && !box.querySelector("[data-says]") ? "저장했습니다." : "";
        if (note && note.textContent !== text) {
            note.textContent = text;
            note.classList.toggle("text-amber-800", changed);
            note.classList.toggle("text-slate-900", !changed);
        }
    }

    for (const type of ["input", "change"]) {
        document.addEventListener(type, () => watched.forEach((form, box) => tell(box)));
    }

    // Reloading or leaving the page asks as closing the dialog does (in the browser's own words).
    window.addEventListener("beforeunload", event => {
        if ([...watched.keys()].some(unsaved)) {
            event.preventDefault();
        }
    });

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

    // "cancel" alone comes from a phone's back button.
    function guard(dialog) {
        dialog.addEventListener("cancel", event => {
            if (event.target === dialog && unsaved(dialog)) {
                event.preventDefault();
                close(dialog);
            }
        });
        dialog.addEventListener("close", event => {
            if (event.target === dialog) {
                const { done, outdated } = watched.get(dialog) ?? {};
                watched.delete(dialog);
                if (done) {
                    window.adminNotice.reloadWith(done.message, done.row); // The list still shows it as it was.
                } else if (outdated) {
                    window.location.reload();
                }
            }
        });
    }

    function page(box, state) {
        watch(box, state);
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
                    window.adminNotice.goWith(link.href, done.message, done.row);
                } else {
                    window.location.assign(link.href);
                }
            }
        });
    }

    /**
     * Saves with save() and goes on with the form: after(saved) makes it the one of what was saved, and message(saved) is
     * what the list tells once the form is left.
     */
    async function stay(box, { save, after, message }) {
        const form = watched.get(box);
        const sent = form.state();
        const stored = await save();
        const done = { message: message(stored), row: stored.id };
        if (watched.get(box) !== form) {
            window.adminNotice.reloadWith(done.message, done.row); // Closed while it was on its way.
            return;
        }
        const untouched = form.state() === sent; // Not written in meanwhile.
        Object.assign(form, { kept: sent, done });
        box.querySelector("[data-close]").textContent = "닫기";
        await after(stored);
        if (untouched) {
            form.kept = form.state(); // after() may have set fields.
        }
        tell(box);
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

    function confirmEach({ buttons, dialog, name = null, opening = null, nameKey, errors, confirm, action, doneMessage, typed = null }) {
        let targetId = null;
        let targetName = null;
        let expected = null;
        const matches = () => typed.value.trim() === expected;
        if (typed) {
            typed.addEventListener("input", () => {
                confirm.disabled = !matches();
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
                    expected = button.dataset.confirmText;
                    typed.value = "";
                    confirm.disabled = true;
                }
                dialog.showModal();
            });
        }
        confirm.addEventListener("click", async () => {
            if (!targetId || (typed && !matches())) {
                return;
            }
            confirm.disabled = true;
            try {
                await action(targetId);
                window.adminNotice.reloadWith(doneMessage(targetName));
            } catch (error) {
                window.adminApi.showErrors(errors, error);
            } finally {
                confirm.disabled = typed ? !matches() : false;
            }
        });
    }

    function editor({ dialog, title, titles, createButton, editButtons, errors, submit, labels = {}, readonlyWhenEditing = [],
                      fill, save, doneMessage, stays = null, fresh = false }) {
        const form = dialog.querySelector("form");
        let targetId = null;
        let adding = true;
        let reading = false;
        guard(dialog);

        function isFor(id) {
            targetId = id;
            title.textContent = id ? titles.edit : titles.create;
            for (const name of readonlyWhenEditing) {
                form.elements[name].readOnly = Boolean(id);
            }
        }

        function show(data, page) {
            form.reset();
            isFor(data?.id ?? null);
            adding = !targetId;
            fill(form.elements, data, page);
            errors.hidden = true;
            openForm(dialog, form);
        }

        /** The page as it is now, while the pressed button shows that it is being read; null when it could not be. */
        async function read(pressed) {
            reading = true;
            pressed.classList.add("opacity-50");
            const page = await window.adminApi.pageNow();
            pressed.classList.remove("opacity-50");
            reading = false;
            return page?.getElementById(dialog.id) ? page : null;
        }

        /** Opens the dialog for the row of the edit button, or for adding when there is none. */
        async function open(button, change = data => data, pressed = button) {
            if (!fresh) {
                show(button && change(button.dataset), document);
                return;
            }
            if (reading) {
                return;
            }
            const page = await read(pressed);
            if (!page) {
                window.adminNotice.show(window.adminApi.connectionError);
                return;
            }
            const now = button && page.querySelector(`:is(${editButtons})[data-id="${CSS.escape(button.dataset.id)}"]`);
            if (button && !now) {
                window.adminNotice.reloadWith("그사이 목록에서 없어졌습니다. 목록을 새로 불러왔습니다.");
                return;
            }
            show(now && change(now.dataset), page);
            watched.get(dialog).outdated = Boolean(now) && button.closest("tr").innerHTML !== now.closest("tr").innerHTML;
        }

        const create = document.querySelector(createButton);
        create?.addEventListener("click", () => open(null, undefined, create));
        for (const button of document.querySelectorAll(editButtons)) {
            button.addEventListener("click", () => open(button));
        }
        form.addEventListener("submit", async event => {
            event.preventDefault();
            submit.disabled = true;
            const send = () => save(targetId, form.elements);
            const message = saved => doneMessage(form.elements, adding, saved);
            let release = null;
            try {
                await window.adminApi.uploaded(form);
                if (stays) {
                    release = hold(dialog);
                    await stay(dialog, {
                        save: send,
                        message,
                        after(saved) {
                            errors.hidden = true;
                            isFor(String(saved.id));
                            return stays(saved);
                        }
                    });
                } else {
                    const saved = await send();
                    watched.delete(dialog);
                    window.adminNotice.reloadWith(message(saved));
                }
            } catch (error) {
                window.adminApi.showErrors(errors, error, labels);
            } finally {
                submit.disabled = false;
                release?.();
                if (dialog.open && !dialog.contains(document.activeElement)) {
                    submit.focus(); // The button lost it while it was off.
                }
            }
        });
        return open;
    }

    function loaded({ buttons, dialog, errors, submit, labels = {}, load, fill, save, doneMessage }) {
        const form = dialog.querySelector("form");
        let targetId = null;
        let targetName = "";
        guard(dialog);
        for (const button of document.querySelectorAll(buttons)) {
            button.addEventListener("click", async () => {
                targetId = button.dataset.id;
                targetName = button.dataset.name;
                errors.hidden = true;
                try {
                    fill(form.elements, await load(targetId), targetName);
                    openForm(dialog, form);
                } catch (error) {
                    window.alert(error.status ? error.message : window.adminApi.connectionError);
                }
            });
        }
        form.addEventListener("submit", async event => {
            event.preventDefault();
            submit.disabled = true;
            try {
                await save(targetId, form.elements);
                dialog.close();
                window.adminNotice.show(doneMessage(targetName));
            } catch (error) {
                window.adminApi.showErrors(errors, error, labels);
            } finally {
                submit.disabled = false;
            }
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

    window.adminDialogs = { confirmEach, confirmDelete, editor, loaded, close, page, stay, saved, tell, fromAddress };
})();
