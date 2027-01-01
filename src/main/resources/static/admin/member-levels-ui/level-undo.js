"use strict";

// Taking back the latest change of many members' levels (templates/admin/level-undo.html), on the member and level pages.
(() => {
    const open = document.querySelector("#level-undo-open");
    if (!open) {
        return; // nothing to take back
    }
    const dialog = document.querySelector("#level-undo-dialog");
    const text = document.querySelector("#level-undo-text");
    const list = document.querySelector("#level-undo-list");
    const left = document.querySelector("#level-undo-left");
    const errors = document.querySelector("#level-undo-errors");
    const confirm = document.querySelector("#level-undo-confirm");
    const bulk = open.closest("dialog");
    const request = window.adminApi.client(open.dataset.api);
    const send = options => request(encodeURIComponent(open.dataset.id), options);

    /** "8로", "10으로": 삼, 육, 십 end in a consonant other than ㄹ. */
    const toLevel = level => `${level}${[0, 3, 6].includes(level % 10) ? "으로" : "로"}`;
    const strong = content => Object.assign(document.createElement("strong"), { className: "font-semibold text-slate-900", textContent: content });

    function show(undo) {
        if (bulk) {
            text.replaceChildren(...(undo.members ? [`레벨 ${toLevel(undo.to)} 바뀐 회원 `,
                strong(`${undo.members.toLocaleString("ko-KR")}명`), "을 원래 레벨로 되돌립니다."] : ["되돌릴 회원이 없습니다."]));
        } else {
            text.replaceChildren(...(undo.highestAfter > undo.highest
                ? ["최고 레벨을 ", strong(`${undo.highest}에서 ${toLevel(undo.highestAfter)}`), " 되돌리고, 함께 바뀐 것도 되돌립니다."]
                : [`최고 레벨은 ${undo.highest} 그대로 두고, 함께 바뀐 것을 되돌립니다.`]));
        }
        list.replaceChildren(...undo.restored.map(line => Object.assign(document.createElement("li"), { textContent: line })));
        list.hidden = !undo.restored.length;
        left.hidden = !undo.left.length;
        left.textContent = `그 뒤에 따로 바뀐 것은 그대로 둡니다: ${undo.left.join(", ")}`;
        confirm.disabled = !undo.members && !undo.restored.length;
    }

    open.addEventListener("click", async () => {
        errors.hidden = true;
        try {
            show(await send({}));
        } catch (error) {
            text.textContent = "";
            list.hidden = true;
            left.hidden = true;
            confirm.disabled = true;
            window.adminApi.showErrors(errors, error, {});
        }
        window.adminDialogs.ask(dialog, open, confirm);
    });

    confirm.addEventListener("click", async () => {
        confirm.disabled = true;
        try {
            await send({ method: "POST" });
            bulk?.close();
            window.adminNotice.reloadWith("레벨 변경을 되돌렸습니다.");
        } catch (error) {
            window.adminApi.showErrors(errors, error, {});
            confirm.disabled = false;
        }
    });
})();
