"use strict";

// An administrator's menu permissions on 메뉴 관리 (admin/menus.html): choosing one (or arriving with #admin-<id>, as from
// 관리자 관리) shows their level on every menu granted per administrator. All of them or a group can be set at once, or as
// another administrator has them. Nothing applies until saved.
// menuPermissions.leave(button) puts the administrator away, asking by that button about levels not saved, and resolves
// to whether it did.
(() => {
    const PREFIX = "#admin-";
    const request = window.adminApi.client("../api/admin/users");
    const screen = document.querySelector("#menu-screen");
    const board = document.querySelector("#menu-board");
    const chooser = document.querySelector("#menu-admin");
    const copyFrom = document.querySelector("#permission-copy");
    const hiddenNote = document.querySelector("#permission-hidden");
    const bar = document.querySelector("#permission-bar");
    const saveButton = document.querySelector("#permission-save");
    // { id, name, hiddenRules, levels: the stored level by menu key }, or null.
    let target = null;

    const readLevels = id => request(`${encodeURIComponent(id)}/menu-permissions`);
    const levelsOf = view => Object.fromEntries(view.menus.map(menu => [menu.key, menu.level]));
    const choicesIn = area => [...area.querySelectorAll(".menu-level")];
    // The menus a button for many sets: its group's, or all of them.
    const choicesOf = button => choicesIn(button.closest(".menu-card") ?? board);
    const nameOf = id => [...chooser.options].find(option => option.value === id)?.text ?? "";

    /** The chosen levels; a menu that is not on the board keeps the stored one. */
    const chosen = () => ({ ...target.levels, ...Object.fromEntries(choicesIn(board).filter(choice => choice.checked)
        .map(choice => [choice.dataset.key, choice.value])) });

    function changedKeys() {
        const now = chosen();
        return Object.keys(now).filter(key => now[key] !== target.levels[key]);
    }

    function mark() {
        const now = chosen();
        const changed = new Set(changedKeys());
        for (const row of board.querySelectorAll(".menu-row")) {
            row.classList.toggle("menu-none", (now[row.dataset.key] ?? "NONE") === "NONE");
            row.classList.toggle("menu-changed", changed.has(row.dataset.key));
        }
        for (const button of screen.querySelectorAll(".set-levels")) {
            button.setAttribute("aria-pressed", String(choicesOf(button)
                .every(choice => choice.checked === (choice.value === button.dataset.level))));
        }
        document.querySelector("#permission-count").textContent = changed.size;
        bar.hidden = changed.size === 0;
    }

    function choose(levels) {
        for (const choice of choicesIn(board)) {
            choice.checked = choice.value === (levels[choice.dataset.key] ?? "NONE");
        }
        mark();
    }

    function warnOfHidden(...texts) {
        const text = texts.filter(Boolean).join(" ");
        hiddenNote.hidden = !text;
        hiddenNote.textContent = text;
    }

    // Rules the buttons do not show (DENY, other priorities) stay on save and win over a level that clashes.
    const ownHidden = () => target.hiddenRules === 0 ? ""
        : `화면에 보이지 않는 규칙 ${target.hiddenRules}개(거부 규칙, 다른 우선순위)는 저장해도 그대로 남고, 겹치는 선택보다 우선합니다.`;

    function keep(id, view) {
        target = { id, name: nameOf(id), hiddenRules: view.hiddenRules, levels: levelsOf(view) };
    }

    function close() {
        target = null;
        chooser.value = "";
        bar.hidden = true;
        screen.dataset.mode = "locked";
        history.replaceState(null, "", window.location.pathname + window.location.search);
    }

    async function leave(button) {
        if (target && changedKeys().length > 0
            && !await window.askBox(button, `'${target.name}'의 바꾼 권한을 저장하지 않았습니다. 저장하지 않고 넘어갈까요?`)) {
            return false;
        }
        close();
        return true;
    }

    async function open(id) {
        try {
            const view = await readLevels(id);
            if (chooser.value !== id) {
                return; // Another one chosen meanwhile.
            }
            keep(id, view);
        } catch (error) {
            close();
            window.adminGroups.alertError(error);
            return;
        }
        document.querySelector("#permission-title").textContent = `${target.name}의 권한`;
        const others = [...chooser.options].filter(option => option.value && option.value !== id);
        copyFrom.replaceChildren(copyFrom.options[0], ...others.map(option => new Option(option.text, option.value)));
        copyFrom.value = "";
        copyFrom.closest("label").classList.toggle("hidden", others.length === 0);
        copyFrom.closest("label").classList.toggle("inline-flex", others.length > 0);
        warnOfHidden(ownHidden());
        screen.dataset.mode = "permissions";
        history.replaceState(null, "", PREFIX + id);
        choose(target.levels);
    }

    chooser.addEventListener("change", async () => {
        const id = chooser.value;
        const before = target?.id ?? "";
        if (!await leave(chooser)) {
            chooser.value = before;
            return;
        }
        if (id) {
            chooser.value = id;
            await open(id);
        }
    });

    copyFrom.addEventListener("change", async () => {
        const id = copyFrom.value;
        if (!id) {
            return;
        }
        const asked = target;
        saveButton.disabled = true;
        try {
            const view = await readLevels(id);
            if (asked !== target || copyFrom.value !== id) {
                return; // Someone else is shown, or another one chosen, meanwhile.
            }
            choose(levelsOf(view));
            warnOfHidden(ownHidden(), view.hiddenRules === 0 ? ""
                : `고른 관리자에게 있는, 화면에 보이지 않는 규칙 ${view.hiddenRules}개(거부 규칙, 다른 우선순위)는 가져오지 않았습니다.`);
        } catch (error) {
            copyFrom.value = "";
            window.adminGroups.alertError(error);
        } finally {
            saveButton.disabled = false;
        }
    });

    screen.addEventListener("click", event => {
        const button = event.target.closest(".set-levels");
        if (button) {
            for (const choice of choicesOf(button)) {
                choice.checked = choice.value === button.dataset.level;
            }
            mark();
        }
    });

    board.addEventListener("change", event => event.target.matches(".menu-level") && mark());

    document.querySelector("#permission-undo").addEventListener("click", () => {
        copyFrom.value = "";
        warnOfHidden(ownHidden());
        choose(target.levels);
    });

    saveButton.addEventListener("click", async () => {
        const { id, name } = target;
        saveButton.disabled = true;
        chooser.disabled = true;
        board.inert = true;
        try {
            keep(id, await request(`${encodeURIComponent(id)}/menu-permissions`, { method: "PUT", json: { menus: chosen() } }));
            copyFrom.value = "";
            warnOfHidden(ownHidden());
            choose(target.levels);
            window.adminNotice.show(`관리자 '${name}'의 메뉴 권한을 저장했습니다.`);
        } catch (error) {
            window.adminGroups.alertError(error);
        } finally {
            saveButton.disabled = false;
            chooser.disabled = false;
            board.inert = false;
        }
    });

    window.addEventListener("beforeunload", event => {
        if (target && changedKeys().length > 0) {
            event.preventDefault();
        }
    });

    const asked = window.location.hash.startsWith(PREFIX) ? window.location.hash.slice(PREFIX.length) : "";
    chooser.value = nameOf(asked) && asked;
    if (chooser.value) {
        open(asked);
    }

    window.menuPermissions = { leave };
})();
