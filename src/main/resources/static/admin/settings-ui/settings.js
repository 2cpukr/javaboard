"use strict";

// The settings screen (admin/site-settings.html, admin/setting-values.html): every value is changed where it stands, in any
// group, and all that was changed is saved together by the bar at the bottom, or nothing when one is refused. The settings are
// the ones the code declares; there is no adding or deleting. Groups and their order: settings-order.js.
// window.adminSettings: request; tabs (the shown group); find() looks again at what is searched; mayLeave(button) asks about
// what is not saved; nameOf(row) and titleOf(row) are what a setting is called and the title it stands under.
window.adminSettings = (() => {
    const request = window.adminApi.client("../api/admin/settings");
    const screen = document.querySelector(".opt-page");
    const form = document.querySelector("#settings-form");
    const groups = [...form.querySelectorAll(".setting-group")];
    const nav = document.querySelector("#setting-tabs");
    const pick = document.querySelector("#setting-pick");
    const picked = pick.querySelector("select");
    const rows = [...form.querySelectorAll(".setting-row")];
    const nameOf = row => row.querySelector(".opt-name > :first-child").textContent;
    const titleOf = row => row.closest(".setting-card").querySelector(".opt-title")?.textContent ?? "";
    /** The name with the title it stands under, for where the two are apart: "댓글 · 최대". */
    const fullName = row => [titleOf(row), nameOf(row)].filter(Boolean).join(" · ");

    // The groups: only the chosen one shows, and a save stays on it. On a phone they are picked from a list.
    const tabs = window.adminTabs.attach({ nav, sections: groups, idOf: section => section.dataset.groupId, address: true });

    function tellPlace() {
        picked.value = tabs.current();
        document.querySelector("#setting-place").textContent = `${picked.selectedIndex + 1} / ${picked.length}`;
        pick.querySelector("[data-step='-1']").disabled = picked.selectedIndex <= 0;
        pick.querySelector("[data-step='1']").disabled = picked.selectedIndex >= picked.length - 1;
    }

    function showGroup(id) {
        tabs.show(id);
        tabs.keep(id);
        tellPlace();
    }

    // 설정 찾기: while something is typed, every group shows only its settings that hold all the words (in the name, the title
    // above it, the key, the explanation or the group's name). No group is chosen meanwhile, and choosing one (or emptying the
    // box) ends the search. What is typed is kept with this place in the tab's history, so a page loaded again after a save, or
    // on Back, still shows it.
    const query = document.querySelector("#setting-query");
    const foundNote = document.querySelector("#setting-found");
    const words = new Map(rows.map(row => [row, [nameOf(row), row.querySelector(".opt-more").textContent,
        row.closest(".setting-card").querySelector(".opt-title, .opt-fold h3")?.textContent, row.closest(".setting-group").dataset.groupName]
        .join(" ").toLowerCase()]));

    function find() {
        const wanted = query.value.toLowerCase().split(/\s+/).filter(Boolean);
        const searching = wanted.length > 0;
        let found = 0;
        for (const row of rows) {
            row.hidden = searching && !wanted.every(word => words.get(row).includes(word));
            found += row.hidden ? 0 : 1;
        }
        for (const box of form.querySelectorAll(".opt-under, .opt-part, .setting-card")) {
            box.hidden = !box.querySelector(".setting-row:not([hidden])");
        }
        // What is found among another screen's settings is not left folded.
        if (searching || screen.classList.contains("opt-finding")) {
            form.querySelectorAll(".opt-fold").forEach(fold => { fold.open = searching; });
        }
        screen.classList.toggle("opt-finding", searching);
        form.classList.toggle("opt-all", searching);
        foundNote.hidden = !searching;
        foundNote.textContent = found > 0 ? `${found}개를 찾았습니다.` : "찾는 설정이 없습니다.";
        if (searching) {
            groups.forEach(group => { group.hidden = !group.querySelector(".setting-row:not([hidden])"); });
            nav.querySelectorAll("[data-tab]").forEach(tab => tab.setAttribute("aria-pressed", "false"));
        } else {
            tabs.show(tabs.current());
        }
        history.replaceState({ ...history.state, settingQuery: query.value }, "");
    }

    function endSearch() {
        if (query.value) {
            query.value = "";
            find();
        }
    }

    query.addEventListener("input", find);
    nav.addEventListener("click", ({ target }) => {
        if (target.closest("[data-tab]")) {
            endSearch();
            tellPlace();
        }
    });
    picked.addEventListener("change", () => {
        const id = picked.value;
        endSearch();
        showGroup(id);
    });
    pick.addEventListener("click", ({ target }) => {
        const step = Number(target.closest("[data-step]")?.dataset.step);
        const next = step && picked.options[picked.selectedIndex + step];
        if (next) {
            endSearch();
            showGroup(next.value);
        }
    });
    document.querySelector("#setting-search").hidden = false;
    pick.hidden = false;
    tellPlace();
    query.value = history.state?.settingQuery ?? "";
    if (query.value) {
        find();
    }

    // What each setting holds, as it is saved, and what is stored of it: what the server put in the box.
    const valueBox = row => row.querySelector("[data-value]");
    const isOn = box => box.type === "checkbox";

    /** A period as it is saved: "90" (days), "18개월", "5년", or a number of months alone. What is no whole number is left to be refused. */
    function period(box) {
        const [input, pick] = [box.querySelector("input"), box.querySelector("select")];
        const typed = input.value.trim();
        if (typed === input.defaultValue && pick.selectedOptions[0].defaultSelected) {
            return box.dataset.stored;
        }
        if (!/^\d+$/.test(typed)) {
            return typed;
        }
        const amount = Number(typed);
        if (amount === 0) {
            return "0";
        }
        const months = { 개월: amount, 년: amount * 12 }[pick.value];
        if (!months) {
            return String(amount);
        }
        return "months" in box.dataset ? String(months) : months % 12 === 0 ? `${months / 12}년` : `${months}개월`;
    }

    function held(row, stored) {
        const box = valueBox(row);
        if (isOn(box)) {
            return String(stored ? box.defaultChecked : box.checked);
        }
        if (box.matches(".opt-choice")) {
            return [...box.querySelectorAll("input")].find(one => stored ? one.defaultChecked : one.checked)?.value ?? null;
        }
        if (box.matches(".opt-span")) {
            return stored ? box.dataset.stored : period(box);
        }
        if (box.options) {
            return stored ? [...box.options].find(option => option.defaultSelected)?.value : box.value;
        }
        return stored ? box.defaultValue : box.value;
    }

    const changeable = rows.filter(valueBox);
    const changedRows = () => changeable.filter(row => held(row, false) !== null && held(row, false) !== held(row, true));

    const bar = document.querySelector("#settings-bar");
    const errors = document.querySelector("#settings-errors");
    const submit = document.querySelector("#settings-submit");
    let saved = false;

    function tell() {
        const changed = changedRows();
        changeable.forEach(row => row.classList.toggle("opt-changed", changed.includes(row)));
        for (const zero of form.querySelectorAll(".opt-zero")) {
            zero.hidden = !/^\s*0+\s*$/.test(zero.parentElement.querySelector("input").value);
        }
        bar.hidden = changed.length === 0;
        bar.querySelector("[data-unsaved]").textContent = `바꾼 설정 ${changed.length}개, 아직 저장 안 됨`;
    }

    /** A line of its own under a setting: what a value would do. */
    function say(row, text) {
        row.querySelector(".opt-warned")?.remove();
        if (text) {
            const line = document.createElement("p");
            line.className = "opt-warned";
            line.setAttribute("role", "status");
            line.textContent = text;
            row.append(line);
        }
    }

    // A setting picked from a few warns what the chosen value would do (e.g. members who could no longer sign in); only the
    // answer to the latest choice is shown. Saving still works.
    const asked = new Map();

    async function warn(row) {
        const turn = (asked.get(row) ?? 0) + 1;
        asked.set(row, turn);
        say(row, "");
        const value = held(row, false);
        if (value === held(row, true)) {
            return;
        }
        try {
            const warnings = await request(`warnings?${new URLSearchParams({ key: row.dataset.key, value })}`);
            if (asked.get(row) === turn && warnings?.length) {
                say(row, warnings.join(" "));
            }
        } catch {
            // A warning is only a help: saving still says what is wrong.
        }
    }

    form.addEventListener("input", tell);
    form.addEventListener("change", ({ target }) => {
        tell();
        const row = target.closest(".setting-row");
        if (row && target.matches("[type=checkbox][data-value], .opt-choice input, select[data-value]")) {
            warn(row);
        }
    });
    form.addEventListener("reset", () => setTimeout(() => {
        window.adminRequestLimits.draw();
        for (const row of changeable) {
            asked.set(row, (asked.get(row) ?? 0) + 1);
            say(row, "");
        }
        errors.hidden = true;
        tell();
    }));

    /** Brings a setting into sight, though its group or the switch above it is closed, and puts the cursor in its value. */
    function go(row) {
        if (row.closest(".setting-group").hidden) {
            endSearch();
            showGroup(row.closest(".setting-group").dataset.groupId);
        }
        row.closest(".opt-fold")?.setAttribute("open", "");
        row.closest(".opt-under")?.closest(".opt-part").classList.add("opt-all");
        row.scrollIntoView({ block: "center" });
        const box = valueBox(row)?.querySelector(":scope.opt-span > input") ?? valueBox(row);
        if (!box) {
            row.querySelector("a")?.focus({ preventScroll: true });
        } else if (row.querySelector("[data-limits]")) {
            window.adminRequestLimits.focus(row);
        } else if (box.matches(".opt-choice")) {
            (box.querySelector("input:checked") ?? box.querySelector("input")).focus({ preventScroll: true });
        } else {
            box.focus({ preventScroll: true });
            if (!isOn(box) && !box.options) {
                box.setSelectionRange(box.value.length, box.value.length);
            }
        }
    }

    // A refused one that is in another group, or among the rows a search left out.
    form.addEventListener("field-wanted", ({ target }) => {
        endSearch();
        showGroup(target.closest(".setting-group").dataset.groupId);
    });

    /** Shows why at the boxes, which bear the names of the settings. */
    function refused(error, changed) {
        const fields = error.fields && Object.fromEntries(Object.entries(error.fields).map(([field, texts]) =>
            [changed[/^settings\[(\d+)]/.exec(field)?.[1]]?.dataset.key ?? field, texts]));
        const labels = Object.fromEntries(changed.map(row => [row.dataset.key, fullName(row)]));
        window.adminApi.showErrors(errors, Object.assign(error, { fields }), labels, form);
    }

    /** Resolves to what to tell once saved, or to "" when it was not. */
    async function save() {
        const changed = changedRows();
        submit.disabled = true;
        errors.hidden = true;
        try {
            const now = new Map((await request()).map(setting => [setting.settingKey, setting.settingValue ?? ""]));
            const lines = text => text?.replaceAll("\r\n", "\n");
            for (const row of changed.filter(row => held(row, true) !== undefined)) {
                const stored = lines(now.get(row.dataset.key));
                window.adminApi.requireSame(held(row, true), isOn(valueBox(row)) ? String(stored?.toLowerCase() === "true") : stored);
            }
            await request("values", { method: "PUT",
                json: { settings: changed.map(row => ({ settingKey: row.dataset.key, settingValue: held(row, false) })) } });
            saved = true;
            return changed.length === 1 ? `'${fullName(changed[0])}' 설정을 저장했습니다.` : `설정 ${changed.length}개를 저장했습니다.`;
        } catch (error) {
            refused(error, changed);
            return "";
        } finally {
            submit.disabled = false;
        }
    }

    form.addEventListener("submit", async event => {
        event.preventDefault();
        const message = changedRows().length > 0 && await save();
        if (message) {
            window.adminNotice.reloadWith(message);
        }
    });

    const mayLeave = window.adminDialogs.leaving({
        unsaved: () => !saved && changedRows().length > 0,
        question: () => "바꾼 설정을 저장할까요?",
        save
    });

    // A link from another screen (신고 관리) opens a setting: #setting-<key>.
    window.adminDialogs.fromAddress("setting-", key => {
        const row = rows.find(one => one.dataset.key === key);
        if (row) {
            go(row);
            row.classList.add("opt-wanted");
        }
    });

    return { request, tabs, find, mayLeave, nameOf, titleOf };
})();
