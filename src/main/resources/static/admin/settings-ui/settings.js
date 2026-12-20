"use strict";

// The settings screen (admin/site-settings.html): settings edited and added in a dialog, deleted when an administrator
// added them. Groups and moving with ▲▼ are common-ui/groups.js.
const request = window.adminApi.client("../api/admin/settings");
const settingDialog = document.querySelector("#setting-dialog");
const settingForm = document.querySelector("#setting-form");
const fields = settingForm.elements;
const settingErrors = document.querySelector("#setting-errors");
const settingSubmit = document.querySelector("#setting-submit");
const textValue = document.querySelector("#text-value");
const booleanValue = document.querySelector("#boolean-value");
const booleanRadios = [...booleanValue.querySelectorAll("input[type=radio]")];
const choiceValue = document.querySelector("#choice-value");
const choiceOptions = document.querySelector("#choice-options");
// One radio of the true/false pair, copied for each fixed value of a choice setting (same look).
const choiceTemplate = booleanRadios[0].closest("label");
const systemDescription = document.querySelector("#system-description");
const settingWarning = document.querySelector("#setting-warning");
const fieldLabels = { settingKey: "설정 키", settingValue: "값", valueType: "값 유형", description: "설명", groupId: "그룹" };
let editing = null;
let editingGroup = "";
let warningAsked = 0;

function reloadWith(message) {
    window.adminNotice.reloadWith(message);
}

function checkedBoolean() {
    return booleanRadios.find(radio => radio.checked)?.value ?? null;
}

function checkedChoice() {
    return choiceOptions.querySelector("input:checked")?.value ?? null;
}

// A setting with fixed values (setting.choices) shows one radio per value, named "value (label)".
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
        code.textContent = choice.value;
        name.textContent = `(${choice.label})`;
        return label;
    }));
}

// BOOLEAN values use the true/false radios, settings with fixed values their own radios, other types the text area;
// only the visible input is enabled.
function showValueInput(isBoolean, value, choices = []) {
    const isChoice = choices.length > 0;
    choiceValue.hidden = !isChoice;
    showChoices(choices, value);
    textValue.hidden = isBoolean || isChoice;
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

// A system setting warns what the chosen value would do (e.g. members who could no longer sign in); only the answer
// to the latest choice is shown.
async function showWarning() {
    const asked = ++warningAsked;
    settingWarning.hidden = true;
    const value = !choiceValue.hidden ? checkedChoice() : booleanValue.hidden ? null : checkedBoolean();
    if (!editing?.system || value === null || value === String(editing.settingValue ?? "").trim().toLowerCase()) {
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

// System settings show their value only; added ones also their type and description.
function openSetting(setting, groupId) {
    editing = setting;
    editingGroup = groupId ?? "";
    settingForm.reset();
    settingErrors.hidden = true;
    settingWarning.hidden = true;
    warningAsked++;
    const system = Boolean(setting?.system);
    document.querySelector("#setting-title").textContent = setting ? "설정 수정" : "설정 추가";
    fields.settingKey.readOnly = Boolean(setting);
    fields.settingKey.value = setting?.settingKey ?? "";
    fields.groupId.value = groupId ?? "";
    fields.valueType.value = setting?.valueType ?? "STRING";
    fields.description.value = setting?.description ?? "";
    for (const element of settingForm.querySelectorAll(".custom-only")) {
        element.hidden = system;
    }
    systemDescription.hidden = !system;
    systemDescription.textContent = system ? setting.description ?? "" : "";
    showValueInput(fields.valueType.value === "BOOLEAN", setting?.settingValue ?? "", setting?.choices ?? []);
    settingDialog.showModal();
}

fields.valueType.addEventListener("change", () => {
    const isBoolean = fields.valueType.value === "BOOLEAN";
    if (isBoolean !== booleanValue.hidden) {
        return;
    }
    // Carry the current value over so switching types does not silently drop it.
    showValueInput(isBoolean, isBoolean ? fields.settingValue.value : checkedBoolean() ?? "");
});

// A new setting starts in the group whose tab is shown.
document.querySelector("#new-setting").addEventListener("click", () => openSetting(null, window.settingTabs.current()));

for (const button of document.querySelectorAll(".edit-setting")) {
    button.addEventListener("click", async () => {
        const row = button.closest(".setting-row");
        try {
            const setting = (await request()).find(candidate => candidate.settingKey === row.dataset.key);
            if (!setting) {
                reloadWith(`설정 '${row.dataset.key}'을(를) 찾을 수 없습니다.`);
                return;
            }
            openSetting(setting, button.closest(".setting-group").dataset.groupId);
        } catch (error) {
            window.adminGroups.alertError(error);
        }
    });
}

settingForm.addEventListener("submit", async event => {
    event.preventDefault();
    const key = fields.settingKey.value.trim().toLowerCase();
    const value = !choiceValue.hidden ? checkedChoice() : booleanValue.hidden ? fields.settingValue.value : checkedBoolean();
    const groupId = fields.groupId.value ? Number(fields.groupId.value) : null;
    settingSubmit.disabled = true;
    try {
        await request("", {
            method: "PUT",
            json: {
                settingKey: key, settingValue: value, valueType: fields.valueType.value,
                description: fields.description.value, groupId
            }
        });
        // The group of an existing setting changes through its own request (a new one is placed by the save).
        if (editing && String(groupId ?? "") !== editingGroup) {
            await window.adminGroups.place(request, key, { groupId });
        }
        window.settingTabs.keep(String(groupId ?? ""));
        reloadWith(`설정 '${key}'을(를) 저장했습니다.`);
    } catch (error) {
        window.adminApi.showErrors(settingErrors, error, fieldLabels);
    } finally {
        settingSubmit.disabled = false;
    }
});

for (const button of document.querySelectorAll(".delete-setting")) {
    button.addEventListener("click", async () => {
        const key = button.closest(".setting-row").dataset.key;
        if (!window.confirm(`설정 '${key}'을(를) 삭제할까요?`)) {
            return;
        }
        try {
            await request(encodeURIComponent(key), { method: "DELETE" });
            reloadWith(`설정 '${key}'을(를) 삭제했습니다.`);
        } catch (error) {
            window.adminGroups.alertError(error);
        }
    });
}

window.adminGroups.attach(request, "미분류");
