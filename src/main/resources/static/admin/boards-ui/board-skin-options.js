"use strict";

// A board's skin settings (the 스킨 설정 button on admin/boards.html, for skins that declare settings): read, one
// number box (or a list, for a setting picked from choices) per setting in #skin-options-dialog, saved.
(() => {
    const request = window.adminApi.client("../api/admin/boards");
    const fieldList = document.querySelector("#skin-options-fields");
    const template = document.querySelector("#skin-option-template");
    const choiceTemplate = document.querySelector("#skin-option-choice-template");
    const labels = {};
    window.adminDialogs.loaded({
        buttons: ".edit-skin-options",
        dialog: document.querySelector("#skin-options-dialog"),
        errors: document.querySelector("#skin-options-errors"),
        submit: document.querySelector("#skin-options-submit"),
        labels,
        load: id => request(`${id}/skin-options`),
        fill(fields, view, name) {
            fieldList.replaceChildren();
            for (const option of view.options) {
                const picked = option.choices.length > 0;
                const item = (picked ? choiceTemplate : template).content.cloneNode(true);
                item.querySelector(".skin-option-label").textContent = option.label;
                const input = item.querySelector("input, select");
                input.name = option.name;
                input.id = item.querySelector("label").htmlFor = `skin-option-${option.name}`;
                if (picked) {
                    input.append(...option.choices.map(choice => new Option(choice.label, choice.value)));
                    const ask = item.querySelector(".opt-ask");
                    ask.hidden = !option.note;
                    ask.title = `${option.label} 설명`;
                    ask.setAttribute("aria-label", ask.title);
                    item.querySelector(".opt-more").textContent = option.note ?? "";
                } else {
                    input.min = option.min;
                    input.max = option.max;
                }
                input.value = option.value;
                labels[option.name] = option.label;
                fieldList.append(item);
            }
            window.explainSettingRows(fieldList);
            document.querySelector("#skin-options-title").textContent = `${name} ${view.skinLabel} 스킨 설정`;
        },
        save(id) {
            const values = {};
            for (const input of fieldList.querySelectorAll("input, select")) {
                values[input.name] = input.value === "" ? null : Number(input.value);
            }
            return request(`${id}/skin-options`, { method: "PUT", json: { values } });
        },
        doneMessage: name => `'${name}' 스킨 설정을 저장했습니다.`,
    });
})();
