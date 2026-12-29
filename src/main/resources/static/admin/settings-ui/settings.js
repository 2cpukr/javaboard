"use strict";

// The settings screen (admin/site-settings.html): a setting's value is edited in a dialog (the settings are the ones
// the code declares; there is no adding or deleting). A setting changed on another screen (its 수정 is a link) has a 그룹
// button that opens the same dialog without the value, to move it to another group. Groups and moving with ▲▼ are common-ui/groups.js.
const request = window.adminApi.client("../api/admin/settings");

// The group tabs: only the chosen group shows, and a save stays on the setting's group.
const settingTabNav = document.querySelector("#setting-tabs");
const settingTabs = window.adminTabs.attach({
    nav: settingTabNav,
    sections: document.querySelectorAll(".setting-group"),
    idOf: section => section.dataset.groupId,
    address: true
});

// 설정 찾기: while something is typed, every group shows only its settings that hold all the words (in the key, the
// description or the group's name), without the buttons that arrange groups. The tabs stay: none is chosen meanwhile, and
// choosing one (or emptying the box) ends the search and shows that group.
// What is typed is kept with this place in the tab's history, so a page loaded again after a save, or on Back, still shows it.
const settingSearch = document.querySelector("#setting-search");
const settingQuery = document.querySelector("#setting-query");
const settingFound = document.querySelector("#setting-found");
const arranging = document.querySelectorAll(".move-group, .rename-group, .delete-group, .move-item, .move-setting");

function findSettings() {
    const words = settingQuery.value.toLowerCase().split(/\s+/).filter(Boolean);
    const searching = words.length > 0;
    let found = 0;
    for (const group of document.querySelectorAll(".setting-group")) {
        let matches = 0;
        for (const row of group.querySelectorAll(".setting-row")) {
            const text = `${row.dataset.key} ${row.querySelector(".setting-note").textContent} ${group.dataset.groupName ?? ""}`
                .toLowerCase();
            row.hidden = !words.every(word => text.includes(word));
            matches += row.hidden ? 0 : 1;
        }
        group.hidden = matches === 0;
        found += matches;
    }
    for (const button of arranging) {
        button.hidden = searching;
    }
    settingFound.hidden = !searching;
    settingFound.textContent = found > 0 ? `${found}개를 찾았습니다.` : "찾는 설정이 없습니다.";
    if (searching) {
        settingTabNav.querySelectorAll("[data-tab]").forEach(tab => tab.setAttribute("aria-pressed", "false"));
    } else {
        settingTabs.show(settingTabs.current());
    }
    history.replaceState({ ...history.state, settingQuery: settingQuery.value }, "");
}

settingQuery.addEventListener("input", findSettings);
settingTabNav.addEventListener("click", event => {
    if (settingQuery.value && event.target.closest("[data-tab]")) {
        settingQuery.value = "";
        findSettings();
    }
});
settingSearch.hidden = false;
settingQuery.value = history.state?.settingQuery ?? "";
if (settingQuery.value) {
    findSettings();
}
const settingTitle = document.querySelector("#setting-title");
const settingDialog = document.querySelector("#setting-dialog");
const settingForm = document.querySelector("#setting-form");
const fields = settingForm.elements;
const settingErrors = document.querySelector("#setting-errors");
const settingSubmit = document.querySelector("#setting-submit");
const textValue = document.querySelector("#text-value");
const booleanValue = document.querySelector("#boolean-value");
const booleanRadios = [...booleanValue.querySelectorAll("input[type=radio]")];
const limitValue = document.querySelector("#limit-value");
const limitRows = document.querySelector("#limit-rows");
const limitTemplate = document.querySelector("#limit-row");
const limitAdd = document.querySelector("#limit-add");
const choiceValue = document.querySelector("#choice-value");
const choiceOptions = document.querySelector("#choice-options");
// One radio of the true/false pair, copied for each fixed value of a choice setting (same look).
const choiceTemplate = booleanRadios[0].closest("label");
const settingDescription = document.querySelector("#setting-description");
const settingWarning = document.querySelector("#setting-warning");
const fieldLabels = { settingKey: "설정 키", settingValue: "값", groupId: "그룹" };
let editing = null;
let editingGroup = "";
let groupOnly = false;
let warningAsked = 0;

function checkedBoolean() {
    return booleanRadios.find(radio => radio.checked)?.value ?? null;
}

function checkedChoice() {
    return choiceOptions.querySelector("input:checked")?.value ?? null;
}

// A setting with fixed values (setting.choices) shows one radio per value, named "value (label)"; a value that is only a number by its
// label alone.
function showChoices(choices, value) {
    const normalized = String(value ?? "").trim().toLowerCase();
    choiceOptions.replaceChildren(...choices.map(choice => {
        const label = choiceTemplate.cloneNode(true);
        const radio = label.querySelector("input");
        radio.name = "settingValueChoice";
        radio.value = choice.value;
        radio.disabled = false;
        radio.checked = choice.value === normalized;
        const [code, name] = label.querySelectorAll("span > span");
        const numbered = /^\d+$/.test(choice.value);
        code.textContent = numbered ? choice.label : choice.value;
        name.textContent = numbered ? "" : `(${choice.label})`;
        return label;
    }));
}

// A request limit ("1분 120" or, not told of, "1분 120 알림 없음" on a line) is edited row by row; the hidden text area holds
// the lines as they are saved. A row left empty is no line.
const SILENT = " 알림 없음";

function addLimit(length = "", unit = "분", max = "", alerts = true) {
    const row = limitTemplate.content.firstElementChild.cloneNode(true);
    row.querySelector(".limit-length").value = length;
    row.querySelector(".limit-unit").value = unit;
    row.querySelector(".limit-max").value = max;
    row.querySelector(".limit-alerts").checked = alerts;
    limitRows.append(row);
    return row;
}

function writeLimits() {
    fields.settingValue.value = [...limitRows.children].map(row => {
        const length = row.querySelector(".limit-length").value.trim();
        const max = row.querySelector(".limit-max").value.replaceAll(",", "").trim();
        return length || max ? `${length}${row.querySelector(".limit-unit").value} ${max}`
            + (row.querySelector(".limit-alerts").checked ? "" : SILENT) : "";
    }).filter(Boolean).join("\n");
}

/** Shows the lines as rows; false when one is not of that form (then the text area shows it). */
function showLimits(value) {
    const lines = value.split("\n").filter(line => line.trim())
        .map(line => /^(\d+)\s*(초|분|시간|일) (\d+)( 알림 없음)?$/.exec(line.trim()));
    limitRows.replaceChildren();
    if (lines.includes(null)) {
        return false;
    }
    lines.forEach(([, length, unit, max, silent]) => addLimit(length, unit, max, !silent));
    return true;
}

for (const type of ["input", "change"]) {
    limitRows.addEventListener(type, writeLimits);
}
limitRows.addEventListener("click", event => {
    const row = event.target.closest(".limit-remove")?.closest(".limit-row");
    if (row) {
        const next = row.nextElementSibling ?? row.previousElementSibling;
        row.remove();
        (next?.querySelector(".limit-remove") ?? limitAdd).focus();
        limitRows.dispatchEvent(new Event("change", { bubbles: true })); // The dialog looks whether it is unsaved.
    }
});
limitAdd.addEventListener("click", () => {
    addLimit().querySelector(".limit-length").focus();
    limitRows.dispatchEvent(new Event("change", { bubbles: true }));
});

// BOOLEAN values use the true/false radios, settings with fixed values their own radios, request limits their rows, other
// types the text area; only the visible input is enabled (the rows' text area too, which holds what is saved).
function showValueInput(isBoolean, value, choices = [], isLimit = false) {
    const isChoice = choices.length > 0;
    choiceValue.hidden = !isChoice;
    showChoices(choices, value);
    limitValue.hidden = !(isLimit && showLimits(value));
    if (limitValue.hidden) {
        limitRows.replaceChildren();
    }
    textValue.hidden = isBoolean || isChoice || !limitValue.hidden;
    booleanValue.hidden = !isBoolean;
    fields.settingValue.disabled = isBoolean || isChoice;
    const normalized = String(value ?? "").trim().toLowerCase();
    for (const radio of booleanRadios) {
        radio.disabled = !isBoolean;
        radio.checked = isBoolean && radio.value === normalized;
    }
    if (!isBoolean && !isChoice) {
        fields.settingValue.value = value ?? "";
    }
}

// A setting warns what the chosen value would do (e.g. members who could no longer sign in); only the answer
// to the latest choice is shown.
async function showWarning() {
    const asked = ++warningAsked;
    settingWarning.hidden = true;
    const value = !choiceValue.hidden ? checkedChoice() : booleanValue.hidden ? null : checkedBoolean();
    if (!editing || value === null || value === String(editing.settingValue ?? "").trim().toLowerCase()) {
        return;
    }
    try {
        const query = new URLSearchParams({ key: editing.settingKey, value });
        const warnings = await request(`warnings?${query}`);
        if (asked === warningAsked && warnings?.length) {
            settingWarning.textContent = warnings.join(" ");
            settingWarning.hidden = false;
        }
    } catch {
        // A warning is only a help: saving still says what is wrong.
    }
}

booleanValue.addEventListener("change", showWarning);
choiceOptions.addEventListener("change", showWarning);

// Fills in what both uses of the dialog show: the setting's key, group and description.
function prepareDialog(setting, groupId, title) {
    editing = setting;
    editingGroup = groupId ?? "";
    settingTitle.textContent = title;
    settingForm.reset();
    settingErrors.hidden = true;
    settingWarning.hidden = true;
    warningAsked++;
    fields.settingKey.value = setting.settingKey;
    fields.groupId.value = groupId ?? "";
    settingDescription.textContent = setting.description ?? "";
}

// Typing starts in the value (after what it holds), not in the key, which cannot be changed.
function focusValue() {
    if (!limitValue.hidden) {
        (limitRows.querySelector(".limit-length") ?? limitAdd).focus();
        return;
    }
    const radios = !choiceValue.hidden ? [...choiceOptions.querySelectorAll("input")] : booleanValue.hidden ? [] : booleanRadios;
    if (radios.length > 0) {
        (radios.find(radio => radio.checked) ?? radios[0]).focus();
        return;
    }
    const end = fields.settingValue.value.length;
    fields.settingValue.focus();
    fields.settingValue.setSelectionRange(end, end);
}

// The dialog with the setting's value in the input its type needs.
function openSetting(setting, groupId) {
    prepareDialog(setting, groupId, "설정 수정");
    groupOnly = false;
    showValueInput(setting.valueType === "BOOLEAN", setting.settingValue ?? "", setting.choices ?? [],
        setting.valueType === "REQUEST_LIMITS");
    window.adminDialogs.open(settingDialog);
    focusValue();
}

// The dialog with the group alone, for a setting whose value is changed on another screen.
function openGroup(setting, groupId) {
    prepareDialog(setting, groupId, "그룹 옮기기");
    groupOnly = true;
    showValueInput(false, "");
    textValue.hidden = true;
    fields.settingValue.disabled = true;
    window.adminDialogs.open(settingDialog);
    fields.groupId.focus();
}

for (const button of document.querySelectorAll(".move-setting")) {
    button.addEventListener("click", () => {
        const row = button.closest(".setting-row");
        openGroup({ settingKey: row.dataset.key, description: row.querySelector(".setting-note").textContent },
            button.closest(".setting-group").dataset.groupId);
    });
}

for (const button of document.querySelectorAll(".edit-setting")) {
    button.addEventListener("click", async () => {
        const row = button.closest(".setting-row");
        try {
            const settings = await window.adminDialogs.readFor(button, () => request());
            const setting = settings?.find(candidate => candidate.settingKey === row.dataset.key);
            if (setting) {
                openSetting(setting, button.closest(".setting-group").dataset.groupId);
            } else if (settings) {
                window.adminNotice.reloadWith(`설정 '${row.dataset.key}'을(를) 찾을 수 없습니다.`);
            }
        } catch (error) {
            window.adminNotice.failed(error);
        }
    });
}

settingForm.addEventListener("submit", async event => {
    event.preventDefault();
    const key = editing.settingKey;
    const value = !choiceValue.hidden ? checkedChoice() : booleanValue.hidden ? fields.settingValue.value : checkedBoolean();
    const groupId = fields.groupId.value ? Number(fields.groupId.value) : null;
    const moved = String(groupId ?? "") !== editingGroup;
    if (groupOnly && !moved) {
        settingDialog.close();
        return;
    }
    settingSubmit.disabled = true;
    try {
        if (!groupOnly) {
            const now = (await request()).find(setting => setting.settingKey === key);
            window.adminApi.requireSame(editing.settingValue, now?.settingValue, { dialog: settingDialog });
            editing = await request("", {
                method: "PUT",
                json: { settingKey: key, settingValue: value }
            });
        }
        // The group changes through its own request.
        if (moved) {
            window.adminDialogs.outdated(settingDialog);
            await window.adminGroups.place(request, key, { groupId });
        }
        settingTabs.keep(String(groupId ?? ""));
        window.adminDialogs.finish(settingDialog, groupOnly
            ? `설정 '${key}'을(를) '${fields.groupId.selectedOptions[0].textContent}' 그룹으로 옮겼습니다.`
            : `설정 '${key}'을(를) 저장했습니다.`);
    } catch (error) {
        window.adminApi.showErrors(settingErrors, error, fieldLabels);
    } finally {
        settingSubmit.disabled = false;
    }
});

window.adminGroups.attach(request, "미분류");

// A link from another screen (신고 관리) opens a setting: #setting-<key>.
window.adminDialogs.fromAddress("setting-", key => {
    const row = document.querySelector(`.setting-row[data-key="${CSS.escape(key)}"]`);
    if (row) {
        settingTabs.show(row.closest(".setting-group").dataset.groupId);
        settingTabs.keep(settingTabs.current());
        row.querySelector(".edit-setting")?.click();
    }
});
