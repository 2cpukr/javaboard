"use strict";

// 내려받기 and 올리기 on the settings screen (admin/site-settings.html, super administrators): 내려받기 is a link to the file.
// A file chosen by 올리기 is compared on the server first; the dialog lists what it would change, and only the checked
// settings are changed, all or none. Each is sent with the value shown as the one now, so a setting changed meanwhile is
// not saved over (409).
(() => {
    const request = window.adminApi.client("../api/admin/settings/file");
    const MAX_SHOWN = 200;
    const upload = document.querySelector("#settings-upload");
    const chosen = document.querySelector("#settings-file");
    const dialog = document.querySelector("#settings-file-dialog");
    const form = document.querySelector("#settings-file-form");
    const note = document.querySelector("#settings-file-note");
    const errors = document.querySelector("#settings-file-errors");
    const list = document.querySelector("#settings-file-changes");
    const template = document.querySelector("#settings-file-change");
    const refusedBox = document.querySelector("#settings-file-refused");
    const submit = document.querySelector("#settings-file-submit");
    let changes = [];

    const boxes = () => [...list.querySelectorAll("input")];
    const shown = value => value === "" ? "(빈 값)" : value.length > MAX_SHOWN ? `${value.slice(0, MAX_SHOWN)}…` : value;

    function row(change) {
        const line = template.content.firstElementChild.cloneNode(true);
        line.querySelector("[data-name]").textContent = change.name;
        line.querySelector("[data-key]").textContent = change.key;
        line.querySelector("[data-now]").textContent = shown(change.now);
        line.querySelector("[data-value]").textContent = shown(change.value);
        line.querySelector("[data-warning]").textContent = change.warnings.join(" ");
        return line;
    }

    function refusal({ key, reason }) {
        const item = document.createElement("li");
        const name = document.createElement("span");
        name.className = "break-all font-mono text-xs";
        name.textContent = key;
        item.append(name, ` ${reason}`);
        return item;
    }

    function count() {
        const picked = boxes().filter(box => box.checked).length;
        submit.textContent = `${picked}개 바꾸기`;
        submit.disabled = picked === 0;
    }

    function open(compared) {
        changes = compared.changes;
        const saved = compared.savedAt ? `${compared.savedAt}에 내려받은 파일입니다. ` : "";
        note.textContent = saved + (changes.length
            ? `지금과 다른 설정이 ${changes.length}개 있습니다. 체크한 것만 바꿉니다.` : "바꿀 수 있는 설정이 없습니다.");
        errors.hidden = true;
        list.replaceChildren(...changes.map(row));
        refusedBox.hidden = compared.refused.length === 0;
        refusedBox.querySelector("p").textContent = `바꿀 수 없는 설정 ${compared.refused.length}개`;
        refusedBox.querySelector("ul").replaceChildren(...compared.refused.map(refusal));
        submit.hidden = changes.length === 0;
        count();
        window.adminDialogs.open(dialog);
    }

    upload.addEventListener("click", () => {
        chosen.value = ""; // The same file may be chosen again.
        chosen.click();
    });

    chosen.addEventListener("change", async () => {
        const [file] = chosen.files;
        if (!file) {
            return;
        }
        let content;
        try {
            content = JSON.parse(await file.text());
        } catch {
            window.adminNotice.show("사이트 설정에서 내려받은 파일이 아닙니다.");
            return;
        }
        try {
            const compared = await window.adminDialogs.readFor(upload, () => request("compare", { method: "POST", json: content }));
            if (compared && !compared.changes.length && !compared.refused.length) {
                window.adminNotice.show("지금 설정과 같은 파일입니다. 바꿀 것이 없습니다.");
            } else if (compared) {
                open(compared);
            }
        } catch (error) {
            window.adminNotice.failed(error);
        }
    });

    list.addEventListener("change", count);

    form.addEventListener("submit", async event => {
        event.preventDefault();
        const picked = boxes();
        const settings = changes.filter((change, at) => picked[at].checked).map(({ key, value, now }) => ({ key, value, now }));
        submit.disabled = true;
        try {
            await request("", { method: "PUT", json: { settings } });
            window.adminDialogs.finish(dialog, `설정 ${settings.length}개를 바꿨습니다.`);
        } catch (error) {
            window.adminApi.showErrors(errors, error);
            submit.disabled = false;
        }
    });
})();
