"use strict";

// Dialog behavior shared by admin pages. Buttons marked data-close close their dialog.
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
(() => {
    for (const button of document.querySelectorAll("dialog [data-close]")) {
        button.addEventListener("click", () => button.closest("dialog").close());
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

        function open(data) {
            targetId = data ? data.id : null;
            form.reset();
            title.textContent = data ? titles.edit : titles.create;
            for (const name of readonlyWhenEditing) {
                form.elements[name].readOnly = Boolean(data);
            }
            fill(form.elements, data);
            errors.hidden = true;
            dialog.showModal();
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
        for (const button of document.querySelectorAll(buttons)) {
            button.addEventListener("click", async () => {
                targetId = button.dataset.id;
                targetName = button.dataset.name;
                errors.hidden = true;
                try {
                    fill(form.elements, await load(targetId), targetName);
                    dialog.showModal();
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

    window.adminDialogs = { confirmEach, confirmDelete, editor, loaded };
})();
