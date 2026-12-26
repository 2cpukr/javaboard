"use strict";

// An administrator's menu permissions on 메뉴 관리 (admin/menus.html): choosing one (or arriving with #admin-<id>, as from
// 관리자 관리) shows their level on every menu granted per administrator. All of them or a group can be set at once, or as
// another administrator has them. Nothing applies until saved.
// An administrator trusted with this (data-deputy) gives only what they have (data-limit of a menu): a level above it
// is shown as text and stays, and "all" or "the same" stops at it. The server checks the same.
// Saving sends every level: when they were changed elsewhere meanwhile, those are shown first, under what was chosen here.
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
    // Whether they may do the same for others; only super administrators see and set it.
    const granter = document.querySelector("#menu-granter");
    const LEVELS = { NONE: "없음", READ: "보기", MANAGE: "관리" };
    const lower = (one, other) => Object.keys(LEVELS)[Math.min(...[one, other].map(level => Object.keys(LEVELS).indexOf(level)))];
    // { id, name, view: what is stored, hiddenRules, menuGranter, levels: the stored level by menu key }, or null.
    let target = null;

    const readLevels = id => request(`${encodeURIComponent(id)}/menu-permissions`);
    const levelsOf = view => Object.fromEntries(view.menus.map(menu => [menu.key, menu.level]));
    const limitOf = element => element.closest(".menu-levels").dataset.limit;
    // The level buttons that can be used: not those of a menu whose level stays.
    const choicesIn = area => [...area.querySelectorAll(".menu-row:not(.menu-stays) .menu-level")];
    // The menus a button for many sets: its group's, or all of them.
    const choicesOf = button => choicesIn(button.closest(".menu-card") ?? board);
    const nameOf = id => [...chooser.options].find(option => option.value === id)?.text ?? "";

    /** Marks the menus whose stored level is above what the signed-in administrator may give, and counts the shown ones. */
    function markStaying() {
        for (const row of board.querySelectorAll(".menu-row:has(.menu-fixed)")) {
            const level = target?.levels[row.dataset.key] ?? "NONE";
            const limit = limitOf(row.querySelector(".menu-fixed"));
            const stays = lower(level, limit) !== level;
            row.classList.toggle("menu-stays", stays);
            row.classList.toggle("menu-away", limit === "NONE" && !stays);
            row.querySelector(".menu-fixed").textContent = LEVELS[level];
        }
        if ("deputy" in screen.dataset) {
            for (const count of board.querySelectorAll(".menu-count")) {
                const part = count.closest("section");
                count.textContent = part.querySelectorAll(".menu-row:not(.menu-away)").length;
                part.querySelector(".menu-card-head .permission-only")?.classList.toggle("menu-away", choicesIn(part).length === 0);
            }
        }
    }

    /** The chosen levels; a menu that is not on the board keeps the stored one. */
    const chosen = () => ({ ...target.levels, ...Object.fromEntries(choicesIn(board).filter(choice => choice.checked)
        .map(choice => [choice.dataset.key, choice.value])) });

    function changedKeys() {
        const now = chosen();
        return Object.keys(now).filter(key => now[key] !== target.levels[key]);
    }

    const granterChanged = () => granter !== null && granter.checked !== target.menuGranter;
    const unsaved = () => target !== null && (changedKeys().length > 0 || granterChanged());

    /** What is saved: the server keeps the levels left out because they are above the limit. */
    function changes() {
        const menus = chosen();
        for (const row of board.querySelectorAll(".menu-stays")) {
            delete menus[row.dataset.key];
        }
        return granter ? { menus, menuGranter: granter.checked } : { menus };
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
                .every(choice => choice.checked === (choice.value === lower(button.dataset.level, limitOf(choice))))));
        }
        document.querySelector("#permission-count").textContent = changed.size;
        document.querySelector("#permission-menus").hidden = changed.size === 0;
        document.querySelector("#permission-granter").hidden = !granterChanged();
        bar.hidden = !unsaved();
    }

    function choose(levels) {
        for (const choice of choicesIn(board)) {
            choice.checked = choice.value === lower(levels[choice.dataset.key] ?? "NONE", limitOf(choice));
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
        target = { id, name: nameOf(id), view, hiddenRules: view.hiddenRules, menuGranter: view.menuGranter, levels: levelsOf(view) };
        markStaying();
        if (granter) {
            granter.checked = view.menuGranter;
        }
    }

    function close() {
        target = null;
        chooser.value = "";
        bar.hidden = true;
        screen.dataset.mode = "locked";
        markStaying();
        history.replaceState(null, "", window.location.pathname + window.location.search);
    }

    const mayLeave = window.adminDialogs.leaving({
        unsaved,
        question: () => `${target.name}의 바꾼 권한${changedKeys().length ? ` ${changedKeys().length}개를` : "을"} 저장할까요?`,
        save
    });

    async function leave(button) {
        if (!await mayLeave(button)) {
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
                choice.checked = choice.value === lower(button.dataset.level, limitOf(choice));
            }
            mark();
        }
    });

    board.addEventListener("change", event => event.target.matches(".menu-level") && mark());
    granter?.addEventListener("change", mark);

    document.querySelector("#permission-undo").addEventListener("click", () => {
        copyFrom.value = "";
        warnOfHidden(ownHidden());
        if (granter) {
            granter.checked = target.menuGranter;
        }
        choose(target.levels);
    });

    /** Refuses to save over what was saved meanwhile; it is stored for this screen from then on, and what was chosen here stays chosen. */
    async function requireStored() {
        const now = await readLevels(target.id);
        if (JSON.stringify(now) === JSON.stringify(target.view)) {
            return;
        }
        const here = chosen();
        const mine = Object.fromEntries(changedKeys().map(key => [key, here[key]]));
        const granting = granterChanged() ? granter.checked : now.menuGranter;
        keep(target.id, now);
        if (granter) {
            granter.checked = granting;
        }
        warnOfHidden(ownHidden());
        choose({ ...target.levels, ...mine });
        throw Object.assign(new Error(`그사이 다른 창에서 ${target.name}의 권한이 바뀌어 저장하지 않았습니다. `
            + "바뀐 권한을 화면에 넣었으니 확인하고 다시 저장하세요."), { status: 409 });
    }

    /** Resolves to what was told of it, or to "" when it was not saved. */
    async function save() {
        const { id, name } = target;
        saveButton.disabled = true;
        chooser.disabled = true;
        board.inert = true;
        try {
            await requireStored();
            keep(id, await request(`${encodeURIComponent(id)}/menu-permissions`, { method: "PUT", json: changes() }));
            copyFrom.value = "";
            warnOfHidden(ownHidden());
            choose(target.levels);
            const message = `관리자 '${name}'의 메뉴 권한을 저장했습니다.`;
            window.adminNotice.show(message);
            return message;
        } catch (error) {
            window.adminGroups.alertError(error);
            return "";
        } finally {
            saveButton.disabled = false;
            chooser.disabled = false;
            board.inert = false;
        }
    }

    saveButton.addEventListener("click", save);

    const asked = window.location.hash.startsWith(PREFIX) ? window.location.hash.slice(PREFIX.length) : "";
    chooser.value = nameOf(asked) && asked;
    if (chooser.value) {
        open(asked);
    }

    window.menuPermissions = { leave };
})();
