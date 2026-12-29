"use strict";

// The settings file screen (admin/settings-file.html). 내려받기 is a plain form; the box of 사이트 설정 checks all of its
// groups. A file chosen in 올리기 is compared on the server, which changes nothing, and everything that differs is shown.
// Only the boards are chosen for: each board here takes the settings of one of the file's boards, or none, and the file is
// compared again. 모두 적용 sends the file again with the mark of what was shown (seen), so nothing else is changed (409).
(() => {
    const MAX_SHOWN = 200; // Characters of a value.
    const MAX_LINES = 500; // Lines of one list.
    const NOT_OURS = "설정 파일 화면에서 내려받은 파일이 아닙니다.";

    window.adminTabs.attach({
        nav: document.querySelector("#settings-file-tabs"),
        sections: document.querySelectorAll(".settings-file-tab"),
        idOf: section => section.dataset.tabId,
        address: true
    });

    const download = document.querySelector("#settings-download");
    const all = document.querySelector("#all-groups");
    const groups = [...download.querySelectorAll("[name=group]")];

    function countGroups() {
        const checked = groups.filter(box => box.checked).length;
        all.checked = checked > 0;
        all.indeterminate = checked > 0 && checked < groups.length;
        document.querySelector("#download-submit").disabled = !download.querySelector("[name]:checked");
    }

    download.addEventListener("change", event => {
        if (event.target === all) {
            groups.forEach(box => { box.checked = all.checked; });
        }
        countGroups();
    });
    countGroups();

    const request = window.adminApi.client("../api/admin/settings-file");
    const upload = document.querySelector("#settings-upload");
    const chosen = document.querySelector("#settings-file");
    const choose = document.querySelector("#upload-choose");
    const changes = document.querySelector("#upload-changes");
    const note = document.querySelector("#upload-note");
    const errors = document.querySelector("#upload-errors");
    const boardBox = document.querySelector("#upload-boards");
    const boardList = document.querySelector("#upload-board-list");
    const settingBox = document.querySelector("#upload-settings");
    const partBox = document.querySelector("#upload-parts");
    const refusedBox = document.querySelector("#upload-refused");
    const apply = document.querySelector("#upload-apply");
    let file = null;
    let seen = null;
    let asked = 0; // Only the answer to the last question is shown.

    const copyOf = id => document.querySelector(id).content.firstElementChild.cloneNode(true);
    const shown = value => value === "" ? "(빈 값)" : value.length > MAX_SHOWN ? `${value.slice(0, MAX_SHOWN)}…` : value;

    function strong(text) {
        const value = document.createElement("span");
        value.className = "whitespace-pre-wrap break-all font-semibold text-slate-900";
        value.textContent = shown(text);
        return value;
    }

    function line({ name, now, value }) {
        const text = document.createElement("div");
        text.className = "break-all";
        text.append(name);
        if (now !== null) {
            text.append(` ${shown(now)}`);
        }
        if (value !== null) {
            text.append(now === null ? " " : " → ", strong(value));
        }
        return text;
    }

    /** The first lines, and how many more there are. */
    function lines(items, make) {
        const made = items.slice(0, MAX_LINES).map(make);
        if (items.length > MAX_LINES) {
            made.push(line({ name: `외 ${items.length - MAX_LINES}개`, now: null, value: null }));
        }
        return made;
    }

    function setting(change) {
        const row = copyOf("#upload-setting");
        row.querySelector("[data-name]").textContent = change.name;
        row.querySelector("[data-key]").textContent = change.key;
        row.querySelector("[data-now]").textContent = shown(change.now);
        row.querySelector("[data-value]").textContent = shown(change.value);
        row.querySelector("[data-warning]").textContent = change.warnings.join(" ");
        return row;
    }

    function part({ title, note: about, folded, lines: items }) {
        const box = copyOf("#upload-part");
        box.querySelector("h3").textContent = title;
        box.querySelector("[data-note]").textContent = about ?? "";
        box.querySelector("[data-note]").hidden = !about;
        let list = box.querySelector("[data-lines]");
        if (folded) {
            const details = copyOf("#upload-folded");
            details.querySelector("summary").textContent = folded;
            list.replaceWith(details);
            list = details.querySelector("[data-lines]");
        }
        list.append(...lines(items, line));
        return box;
    }

    function refusal({ kind, key, reason }) {
        const item = document.createElement("li");
        const name = document.createElement("span");
        name.className = "break-all font-mono text-xs";
        name.textContent = key;
        item.append(kind ? `${kind} ` : "", name, ` ${reason}`);
        return item;
    }

    function board(here, inFile) {
        const row = copyOf("#upload-board");
        row.dataset.id = here.id;
        row.querySelector("[data-name]").textContent = here.name;
        row.querySelector("[data-code]").textContent = `/${here.code}`;
        const select = row.querySelector("select");
        select.append(new Option("넣지 않음", ""), ...inFile.map((name, at) => new Option(`파일의 "${name}" 설정`, at)));
        select.addEventListener("change", () => {
            select.classList.toggle("border-indigo-600", select.value !== "");
            compare(select);
        });
        return row;
    }

    /** The rows are made once for a file, so the list being chosen from keeps its place; then only their lines change. */
    function showBoards(boards) {
        boardBox.hidden = !boards;
        if (!boards) {
            boardList.replaceChildren();
            return;
        }
        if (!boardList.childElementCount) {
            boardList.append(...boards.here.map(here => board(here, boards.inFile)));
        }
        for (const here of boards.here) {
            const row = boardList.querySelector(`[data-id="${here.id}"]`);
            const same = here.from !== null && !here.lines.length;
            row?.querySelector("[data-lines]").replaceChildren(...same
                ? [line({ name: "바뀔 것이 없습니다.", now: null, value: null })] : here.lines.map(line));
        }
    }

    function show(compared) {
        seen = compared.seen;
        const saved = compared.savedAt ? `${compared.savedAt}에 내려받은 파일입니다. ` : "";
        const boards = compared.parts.find(({ boards: list }) => list)?.boards ?? null;
        const parts = compared.parts.filter(({ lines: items }) => items.length);
        const any = compared.changes.length + parts.length > 0 || Boolean(boards?.here.some(({ lines: items }) => items.length));
        note.textContent = `${chosen.files[0].name}, ${saved}`
            + (any ? "아래 것만 바뀌고 나머지는 이미 같습니다. 적용하기 전에는 아무것도 바뀌지 않습니다."
                : boards ? "게시판 설정 말고는 바뀔 것이 없습니다." : "바뀔 것이 없습니다.");
        errors.hidden = true;
        showBoards(boards);
        settingBox.hidden = !compared.changes.length;
        settingBox.querySelector("h3").textContent = `사이트 설정 ${compared.changes.length}개`;
        settingBox.querySelector("div").replaceChildren(...compared.changes.map(setting));
        partBox.replaceChildren(...parts.map(part));
        refusedBox.hidden = !compared.refused.length;
        refusedBox.querySelector("p").textContent = `적용하지 않는 것 ${compared.refused.length}개`;
        refusedBox.querySelector("ul").replaceChildren(...lines(compared.refused, refusal));
        apply.disabled = !any;
        choose.hidden = true;
        changes.hidden = false;
    }

    /** Which of the file's boards each board here takes its settings from. */
    function picked() {
        return Object.fromEntries([...boardList.children].map(row => [row.dataset.id, row.querySelector("select").value])
            .filter(([, from]) => from !== ""));
    }

    async function compare(pressed) {
        const question = ++asked;
        apply.disabled = true;
        pressed.setAttribute("aria-busy", "true");
        try {
            const compared = await request("compare", { method: "POST", json: { file, boards: picked() } });
            if (question === asked) {
                show(compared);
            }
        } catch (error) {
            if (question === asked && changes.hidden) {
                window.adminNotice.failed(error);
            } else if (question === asked) {
                window.adminApi.showErrors(errors, error);
            }
        } finally {
            pressed.removeAttribute("aria-busy");
        }
    }

    upload.addEventListener("click", () => {
        chosen.value = ""; // The same file may be chosen again.
        chosen.click();
    });

    chosen.addEventListener("change", async () => {
        if (!chosen.files.length) {
            return;
        }
        try {
            file = JSON.parse(await chosen.files[0].text());
        } catch {
            window.adminNotice.show(NOT_OURS);
            return;
        }
        boardList.replaceChildren();
        await compare(upload);
    });

    document.querySelector("#upload-cancel").addEventListener("click", () => {
        asked++;
        file = null;
        boardList.replaceChildren();
        changes.hidden = true;
        choose.hidden = false;
        upload.focus();
    });

    apply.addEventListener("click", async () => {
        apply.disabled = true;
        try {
            await request("", { method: "PUT", json: { file, boards: picked(), seen } });
            window.adminNotice.reloadWith("설정 파일을 적용했습니다.");
        } catch (error) {
            window.adminApi.showErrors(errors, error);
            errors.scrollIntoView({ block: "center" });
            apply.disabled = false;
        }
    });
})();
