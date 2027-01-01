"use strict";

// A settings screen made of several forms (미니 게임, 봇 차단, 메일 설정 ...): its values stand in rows (admin/setting-rows.html),
// shown a tab at a time, and one bar at the bottom (setting-rows :: bar) saves all that was changed in any of its forms.
// Parts of the screen that belong to a tab carry data-section, its id; the tabs are the .opt-tabs of the .opt-page. A screen
// without tabs has none of both. data-shown of the tabs is the one an address without a mark opens.
// adminSettingForms.add(form, { send, done }): send(values) saves the form, values being what its fields hold by name ("true" or
// "false" of a switch), done tells so. What is saved elsewhere meanwhile is not
// saved over (adminApi.requireDrawn). Forms saved one after the other: one refused keeps what is typed in it, and the ones
// before it are saved. On a screen with tabs the tab of the one refused is opened
// and its name told before the reason: the bar stays in sight of every tab.
// A form that is one of several in its tab is told by the event "setting-wanted" that one of its boxes is to be seen.
window.adminSettingForms = (() => {
    const screen = document.querySelector(".opt-page");
    const nav = screen.querySelector(".opt-tabs");
    const bar = document.querySelector("#settings-bar");
    const errors = document.querySelector("#settings-errors");
    const submit = bar.querySelector("[type=submit]");
    const forms = [];
    let saved = false;

    const tabs = nav && window.adminTabs.attach({ nav, sections: document.querySelectorAll("[data-section]"),
        idOf: section => section.dataset.section, address: true });
    if (nav?.dataset.shown && !window.location.hash.startsWith("#tab-")) {
        tabs.show(nav.dataset.shown);
    }

    const isChoice = field => field.type === "checkbox" || field.type === "radio";
    const isChanged = field => isChoice(field) ? field.checked !== field.defaultChecked
        : field.options ? [...field.options].some(option => option.selected !== option.defaultSelected)
        : field.value !== field.defaultValue;
    const changedFields = form => [...form.elements].filter(field => field.name && field.type !== "hidden" && isChanged(field));
    /** A row holds one setting, whatever number of boxes it is chosen with. */
    const changedRows = form => new Set(changedFields(form).map(field => field.closest(".opt-row") ?? field));
    const changedForms = () => forms.filter(({ form }) => changedFields(form).length > 0);

    /** What a field is called, with the title it stands under: "포인트 · 가장 많이". */
    function nameOf(field) {
        const row = field.closest(".opt-row");
        const title = row?.closest(".setting-card")?.querySelector(":scope > .opt-title")?.textContent.trim();
        const name = row?.querySelector(".opt-name > :first-child")?.textContent.trim();
        return name ? [title, name].filter(Boolean).join(" · ") : field.name;
    }

    function tell() {
        const rows = new Set(forms.flatMap(({ form }) => [...changedRows(form)]));
        screen.querySelectorAll(".opt-row").forEach(row => row.classList.toggle("opt-changed", rows.has(row)));
        bar.hidden = saved || rows.size === 0;
        bar.querySelector("[data-unsaved]").textContent = `바꾼 설정 ${rows.size}개, 아직 저장 안 됨`;
        // Enter in a box sends the form that is shown.
        const here = forms.find(({ form }) => form.offsetHeight > 0)?.form.id;
        if (here) {
            bar.querySelectorAll("button").forEach(button => button.setAttribute("form", here));
        }
    }

    /** Opens the tab a field stands in. Returns the tab's name, or "" on a screen without tabs. */
    function open(field) {
        const section = tabs && field?.closest("[data-section]");
        if (!section) {
            return "";
        }
        if (section.hidden) {
            tabs.show(section.dataset.section);
            tabs.keep(section.dataset.section);
        }
        const tab = tabs.tab(section.dataset.section);
        return tab ? tab.dataset.name ?? tab.textContent.trim() : "";
    }

    /** Brings a field into sight, though its tab is another one. */
    function go(field) {
        open(field);
        field.form.dispatchEvent(new Event("setting-wanted"));
        tell();
        const limits = field.closest("[data-limits]");
        if (limits) {
            window.adminRequestLimits.focus(limits);
        } else {
            field.focus({ preventScroll: true });
        }
        (field.closest(".opt-row") ?? field).scrollIntoView({ block: "center" });
    }

    /** What the boxes hold is what is stored now. */
    function store(form) {
        for (const field of form.elements) {
            if (isChoice(field)) {
                field.defaultChecked = field.checked;
            } else if (field.options) {
                [...field.options].forEach(option => { option.defaultSelected = option.selected; });
            } else if ("defaultValue" in field && field.type !== "hidden") {
                field.defaultValue = field.value;
            }
        }
    }

    /** What the fields hold, by name. */
    function valuesOf(form) {
        const values = {};
        for (const field of form.elements) {
            if (field.name && (field.type !== "radio" || field.checked)) {
                values[field.name] = field.type === "checkbox" ? String(field.checked) : field.value;
            }
        }
        return values;
    }

    /** Resolves to what to tell once all is saved, or to "" when something was not. */
    async function save() {
        const changed = changedForms();
        const wrong = changed.flatMap(({ form }) => [...form.elements]).find(field => !field.checkValidity());
        if (wrong) {
            go(wrong);
            wrong.reportValidity();
            return "";
        }
        submit.disabled = true;
        errors.replaceChildren();
        errors.hidden = true;
        let current = null;
        try {
            for (current of changed) {
                await window.adminApi.requireDrawn(current.form);
                await current.send(valuesOf(current.form));
                store(current.form);
                await window.adminApi.drawnAnew(current.form);
            }
            saved = true;
            return changed.length === 1 ? changed[0].done : "바꾼 설정을 모두 저장했습니다.";
        } catch (error) {
            const fields = [...current.form.elements].filter(field => field.name);
            const labels = Object.fromEntries(fields.map(field => [field.name, nameOf(field)]));
            window.adminApi.showErrors(errors, error, labels);
            const refused = Object.keys(error.fields ?? {}).map(name => name.replace(/\[\d+]$/, ""));
            const first = fields.find(field => refused.includes(field.name));
            // A server that was not reached refused no form. A reason that names no field is about what was changed.
            const tab = error.status ? open(first ?? changedFields(current.form)[0]) : "";
            if (tab) {
                errors.querySelector("p").prepend(`${tab}: `);
            }
            if (first) {
                go(first);
            } else {
                tell();
            }
            return "";
        } finally {
            submit.disabled = false;
        }
    }

    function add(form, { send, done }) {
        forms.push({ form, send, done });
        form.dataset.kept = ""; // Something else saved on the screen loads it again (site-ui/stored-forms.js).
        form.noValidate = true; // The browser could not point at a box of a tab that is not shown: go() shows it first.
        form.addEventListener("submit", async event => {
            event.preventDefault();
            const message = !submit.disabled && changedForms().length > 0 && await save();
            if (message) {
                window.adminNotice.reloadWith(message);
            }
        });
        form.addEventListener("reset", () => {
            errors.hidden = true;
            // One press puts back every form of the screen.
            changedForms().filter(other => other.form !== form).forEach(other => other.form.reset());
            // Once the boxes hold what they did: counts, and rows that depend on others.
            setTimeout(() => {
                window.adminRequestLimits?.draw();
                form.dispatchEvent(new Event("input", { bubbles: true }));
            });
        });
        tell();
    }

    for (const type of ["input", "change", "click"]) {
        document.addEventListener(type, tell);
    }
    window.addEventListener("pageshow", tell);

    window.adminDialogs.leaving({
        kept: true,
        unsaved: () => !saved && changedForms().length > 0,
        question: () => "바꾼 설정을 저장할까요?",
        save
    });

    return { add, tell };
})();
