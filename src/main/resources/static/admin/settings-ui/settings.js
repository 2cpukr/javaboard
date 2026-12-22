"use strict";

// The settings screen (admin/site-settings.html): a setting's value is edited in a dialog (the settings are the ones
// the code declares; there is no adding or deleting). Groups and moving with ▲▼ are common-ui/groups.js.
const request = window.adminApi.client("../api/admin/settings");

// The group tabs: only the chosen group shows, and a save stays on the setting's group.
const settingTabs = window.adminTabs.attach({
    nav: document.querySelector("#setting-tabs"),
    sections: document.querySelectorAll(".setting-group"),
    idOf: section => section.dataset.groupId,
    address: true
});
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
const settingDescription = document.querySelector("#setting-description");
const settingWarning = document.querySelector("#setting-warning");
const fieldLabels = { settingKey: "설정 키", settingValue: "값", groupId: "그룹" };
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

// The dialog shows the setting's key and description and its value in the input its type needs.
function openSetting(setting, groupId) {
    editing = setting;
    editingGroup = groupId ?? "";
    settingForm.reset();
    settingErrors.hidden = true;
    settingWarning.hidden = true;
    warningAsked++;
    fields.settingKey.value = setting.settingKey;
    fields.groupId.value = groupId ?? "";
    settingDescription.textContent = setting.description ?? "";
    showValueInput(setting.valueType === "BOOLEAN", setting.settingValue ?? "", setting.choices ?? []);
    settingDialog.showModal();
}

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
    const key = editing.settingKey;
    const value = !choiceValue.hidden ? checkedChoice() : booleanValue.hidden ? fields.settingValue.value : checkedBoolean();
    const groupId = fields.groupId.value ? Number(fields.groupId.value) : null;
    settingSubmit.disabled = true;
    try {
        await request("", {
            method: "PUT",
            json: { settingKey: key, settingValue: value }
        });
        // The group changes through its own request.
        if (String(groupId ?? "") !== editingGroup) {
            await window.adminGroups.place(request, key, { groupId });
        }
        settingTabs.keep(String(groupId ?? ""));
        reloadWith(`설정 '${key}'을(를) 저장했습니다.`);
    } catch (error) {
        window.adminApi.showErrors(settingErrors, error, fieldLabels);
    } finally {
        settingSubmit.disabled = false;
    }
});

window.adminGroups.attach(request, "미분류");
