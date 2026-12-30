"use strict";

// 그룹·순서 바꾸기 of the settings screen: each group shows its settings as one plain list with ▲▼ and 그룹 옮기기 instead of
// their values, and its own ▲▼, 이름 변경 and 삭제 (common-ui/groups.js). It stays on through the reload after each step, by
// this place in the tab's history.
(() => {
    const { request, tabs, mayLeave, nameOf, titleOf } = window.adminSettings;
    const button = document.querySelector("#arrange-settings");
    const screen = document.querySelector(".opt-page");
    const query = document.querySelector("#setting-query");
    const template = document.querySelector("#order-row");

    function list(section) {
        const order = document.createElement("div");
        order.className = "opt-card setting-order-list";
        const rows = [...section.querySelectorAll(".setting-row")].sort((one, other) => one.dataset.place - other.dataset.place);
        rows.forEach((row, at) => {
            const line = template.content.firstElementChild.cloneNode(true);
            const name = nameOf(row);
            line.dataset.key = row.dataset.key;
            line.querySelector(".order-title").textContent = titleOf(row);
            line.querySelector(".order-name").textContent = name;
            line.querySelector(".order-key").textContent = row.dataset.key;
            const [up, down] = line.querySelectorAll(".move-item");
            up.setAttribute("aria-label", `${name} 위로`);
            down.setAttribute("aria-label", `${name} 아래로`);
            up.disabled = at === 0;
            down.disabled = at === rows.length - 1;
            line.querySelector(".move-setting").setAttribute("aria-label", `${name} 그룹 옮기기`);
            order.append(line);
        });
        section.append(order);
    }

    function start() {
        query.value = "";
        window.adminSettings.find();
        document.querySelectorAll(".setting-group").forEach(list);
        screen.classList.add("opt-arranging");
        document.querySelector("#setting-search").hidden = true;
        document.querySelector("#new-group").hidden = false;
        button.textContent = "순서 바꾸기 끝내기";
        button.setAttribute("aria-pressed", "true");
        history.replaceState({ ...history.state, arranging: true }, "");
        window.adminGroups.attach(request, "미분류");
    }

    button.addEventListener("click", async () => {
        if (button.getAttribute("aria-pressed") === "true") {
            history.replaceState({ ...history.state, arranging: false }, "");
            window.adminNotice.reloadWith();
        } else if (await mayLeave(button)) {
            document.querySelector("#settings-form").reset();
            start();
        }
    });
    if (history.state?.arranging && !document.body.classList.contains("admin-read-only")) {
        start();
    }

    const dialog = document.querySelector("#setting-group-dialog");
    const form = document.querySelector("#setting-group-form");
    const errors = document.querySelector("#setting-group-errors");
    const submit = document.querySelector("#setting-group-submit");
    const chosen = form.elements.groupId;
    let moving = null;

    document.addEventListener("click", ({ target }) => {
        const row = target.closest?.(".move-setting")?.closest(".setting-order");
        if (row) {
            moving = { key: row.dataset.key, group: row.closest(".setting-group").dataset.groupId,
                name: row.querySelector(".order-name").textContent };
            errors.hidden = true;
            document.querySelector("#setting-group-name").textContent = moving.name;
            chosen.value = moving.group;
            window.adminDialogs.open(dialog);
            chosen.focus();
        }
    });
    form.addEventListener("submit", async event => {
        event.preventDefault();
        if (chosen.value === moving.group) {
            dialog.close();
            return;
        }
        submit.disabled = true;
        try {
            await window.adminGroups.place(request, moving.key, { groupId: chosen.value ? Number(chosen.value) : null });
            tabs.keep(chosen.value);
            window.adminDialogs.finish(dialog, `'${moving.name}' 설정을 '${chosen.selectedOptions[0].textContent}' 그룹으로 옮겼습니다.`);
        } catch (error) {
            window.adminApi.showErrors(errors, error, { groupId: "그룹" });
        } finally {
            submit.disabled = false;
        }
    });
})();
