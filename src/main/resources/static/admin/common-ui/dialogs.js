"use strict";

// Dialog behavior shared by admin pages. Buttons marked data-close close their dialog. A form dialog (editor, loaded)
// with changes that are not saved asks before it closes, by those buttons or by Esc, or before the page is left, and says so in its [data-unsaved]; adminDialogs.close(dialog, button)
// closes one the same way from a script (asking by that button) and resolves to whether it did.
// adminDialogs.confirmEach({...}) wires row buttons (data-id and a name attribute) that open a confirm dialog;
// confirming runs action(id), then reloads the page with doneMessage(name) in the header notice. With typed (an input),
// confirm stays off until what is typed there matches the row button's data-confirm-text (for steps that cannot be
// undone).
// adminDialogs.editor({...}) runs one form dialog for adding (createButton) and changing (editButtons, whose data-*
// attributes fill the form): fill(fields, data) gets null data when adding, save(id, fields) gets a null id when
// adding, and doneMessage(fields, adding, saved) (saved: what save resolved to) is shown after the page reloads. Fields named in readonlyWhenEditing are
// read-only while changing (e.g. a code fixed once created).
// adminDialogs.confirmDelete({ buttons, action, doneMessage }) is confirmEach with the screen's standard delete
// dialog (#delete-dialog with #delete-name, #delete-errors and #delete-confirm; the row button's data-name).
// adminDialogs.loaded({...}) runs a form dialog for one row's settings read from the server: a row button (data-id,
// data-name) runs load(id), fill(fields, data, name) shows it (and the title), and submitting runs save(id, fields);
// doneMessage(name) is shown without reloading the page.
// adminDialogs.fromAddress(prefix, open) runs open(rest) when another screen linked here with #<prefix><rest> to open a
// dialog at once. The mark is taken off the address first, so the reload after saving does not open it again; an
// administrator who may only look gets no dialog.
(() => {
    /** What the form dialogs held when they opened, by dialog (only while open). */
    const opened = new WeakMap();

    /** Every field as it stands, in one text to compare. */
    const stateOf = form => JSON.stringify([...form.elements].filter(field => field.type !== "file" || field.value)
        .map(field => ["checkbox", "radio"].includes(field.type) ? field.checked : field.value));

    function openForm(dialog, form) {
        opened.set(dialog, { form, state: stateOf(form) });
        tell(dialog);
        dialog.showModal();
    }

    function unsaved(dialog) {
        const start = opened.get(dialog);
        return Boolean(start) && stateOf(start.form) !== start.state;
    }

    /** "아직 저장 안 됨" beside the buttons of a form dialog whose fields are not as they were. */
    function tell(dialog) {
        const note = dialog.querySelector("[data-unsaved]");
        const text = unsaved(dialog) ? "아직 저장 안 됨" : "";
        if (note && note.textContent !== text) {
            note.textContent = text;
        }
    }

    for (const type of ["input", "change"]) {
        document.addEventListener(type, event => {
            const dialog = event.target.closest?.("dialog");
            if (opened.has(dialog)) {
                tell(dialog);
            }
        });
    }

    // Reloading or leaving the page asks as closing the dialog does (in the browser's own words).
    window.addEventListener("beforeunload", event => {
        if ([...document.querySelectorAll("dialog[open]")].some(unsaved)) {
            event.preventDefault();
        }
    });

    async function close(dialog, button = dialog.querySelector("[data-close]") ?? dialog) {
        const closes = !unsaved(dialog)
            || await window.askBox(button, "저장하지 않은 내용이 있습니다. 저장하지 않고 닫을까요?");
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
        if (opened.has(dialog)) {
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
                opened.delete(dialog);
            }
        });
    }

    function confirmEach({ buttons, dialog, name, nameKey, errors, confirm, action, doneMessage, typed = null }) {
        let targetId = null;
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
                name.textContent = button.dataset[nameKey];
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
                window.adminNotice.reloadWith(doneMessage(name.textContent));
            } catch (error) {
                window.adminApi.showErrors(errors, error);
            } finally {
                confirm.disabled = typed ? !matches() : false;
            }
        });
    }

    function editor({ dialog, title, titles, createButton, editButtons, errors, submit, labels = {}, readonlyWhenEditing = [],
                      fill, save, doneMessage }) {
        const form = dialog.querySelector("form");
        let targetId = null;
        guard(dialog);

        function open(data) {
            targetId = data ? data.id : null;
            form.reset();
            title.textContent = data ? titles.edit : titles.create;
            for (const name of readonlyWhenEditing) {
                form.elements[name].readOnly = Boolean(data);
            }
            fill(form.elements, data);
            errors.hidden = true;
            openForm(dialog, form);
        }

        document.querySelector(createButton)?.addEventListener("click", () => open(null));
        for (const button of document.querySelectorAll(editButtons)) {
            button.addEventListener("click", () => open(button.dataset));
        }
        form.addEventListener("submit", async event => {
            event.preventDefault();
            submit.disabled = true;
            try {
                const saved = await save(targetId, form.elements);
                opened.delete(dialog);
                window.adminNotice.reloadWith(doneMessage(form.elements, targetId === null, saved));
            } catch (error) {
                window.adminApi.showErrors(errors, error, labels);
            } finally {
                submit.disabled = false;
            }
        });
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

    window.adminDialogs = { confirmEach, confirmDelete, editor, loaded, close, fromAddress };
})();
