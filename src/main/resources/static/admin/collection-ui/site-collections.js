"use strict";

// "사이트 모음" (admin/site-collections.html): makes a collection, gives it to a manager found by nickname or username, orders and
// deletes them.
(() => {
    const request = window.adminApi.client("../api/admin/site-collections");
    const dialog = document.querySelector("#collection-dialog");
    const form = dialog.querySelector("form");
    const errors = document.querySelector("#collection-errors");
    const submit = document.querySelector("#collection-submit");
    const found = document.querySelector("#found-managers");
    const nobody = document.querySelector("#found-nobody");
    const template = document.querySelector("#manager-template");
    const current = document.querySelector("#current-manager");
    let target = null;

    function open(row) {
        target = row ? row.dataset : null;
        form.reset();
        errors.hidden = true;
        nobody.hidden = true;
        found.replaceChildren();
        document.querySelector("#collection-dialog-title").textContent = row ? `"${target.name}" 담당자` : "모음 만들기";
        document.querySelector("#collection-title-field").hidden = Boolean(row);
        document.querySelector("#new-help").hidden = Boolean(row);
        document.querySelector("#manager-help").hidden = !row || !target.manager;
        document.querySelector("#no-manager").hidden = !row || !target.manager;
        current.hidden = !row;
        current.textContent = row ? `지금: ${row.cells[1].textContent.trim()}` : "";
        submit.textContent = row ? "저장" : "만들기";
        window.adminDialogs.open(dialog);
    }

    async function find() {
        const text = form.elements.find.value.trim();
        if (!text) {
            return;
        }
        errors.hidden = true;
        try {
            const people = await request(`managers?q=${encodeURIComponent(text)}`);
            nobody.hidden = people.length > 0;
            found.replaceChildren(...people.map(person => {
                const label = template.content.cloneNode(true);
                const radio = label.querySelector("input");
                radio.value = person.username;
                radio.disabled = !person.allowed;
                label.querySelector("b").textContent = person.nickname ?? person.username;
                label.querySelector("small").textContent = person.note;
                return label;
            }));
            const pickable = found.querySelectorAll("input:enabled");
            if (pickable.length === 1) {
                pickable[0].checked = true;
            }
        } catch (error) {
            window.adminApi.showErrors(errors, error);
        }
    }

    document.querySelector("#find-manager").addEventListener("click", find);
    form.elements.find.addEventListener("keydown", event => {
        if (event.key === "Enter" && !event.isComposing) {
            event.preventDefault();
            find();
        }
    });
    document.querySelector("#new-collection").addEventListener("click", () => open(null));
    for (const button of document.querySelectorAll(".change-manager")) {
        button.addEventListener("click", () => open(button.closest("tr")));
    }

    form.addEventListener("submit", async event => {
        event.preventDefault();
        const manager = form.querySelector("input[name=manager]:checked")?.value ?? null;
        if (target && manager === null) {
            dialog.close();
            return;
        }
        submit.disabled = true;
        try {
            if (target) {
                await request(`${target.id}/manager`, { method: "PUT", json: { manager } });
            } else {
                await request("", { method: "POST", json: { title: form.elements.title.value, manager } });
            }
            window.adminDialogs.finish(dialog, target ? "담당자를 바꿨습니다." : "모음을 만들었습니다.");
        } catch (error) {
            window.adminApi.showErrors(errors, error, { title: "제목", manager: "담당자" });
        } finally {
            submit.disabled = false;
        }
    });

    window.adminApi.moveButtons(request, { buttons: ".move-collection", row: "tr", path: id => `${id}/place` });
    window.adminDialogs.confirmDelete({
        buttons: ".delete-collection",
        action: id => request(id, { method: "DELETE" }),
        doneMessage: name => `모음 "${name}"을(를) 없앴습니다.`
    });
})();
