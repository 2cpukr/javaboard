"use strict";

// AI로 쓴 글·댓글: the rows picked are deleted together through POST ../../api/admin/mcp/written/delete, after a question that
// says how many comments go with them. What could not be deleted is told in the notice of the reloaded page.
const request = window.adminApi.client("../../api/admin/mcp/written");
const table = document.querySelector("#written");
const every = document.querySelector("#written-all");
const button = document.querySelector("#written-delete");
const dialog = document.querySelector("#written-dialog");
const confirm = document.querySelector("#written-confirm");
const errors = document.querySelector("#written-errors");
const kind = table.dataset.kind;
const comments = table.dataset.comments === "true";
const boxes = [...table.querySelectorAll("input[name=picked]")];
const picked = () => boxes.filter(box => box.checked);

function tell() {
    const count = picked().length;
    every.checked = count > 0 && count === boxes.length;
    every.indeterminate = count > 0 && count < boxes.length;
    if (button) {
        button.disabled = count === 0;
        document.querySelector("#written-picked").textContent = count ? `${count}개 고름` : "";
    }
}

table.addEventListener("change", event => {
    if (event.target === every) {
        boxes.forEach(box => { box.checked = every.checked; });
    }
    tell();
});

button?.addEventListener("click", () => {
    const chosen = picked();
    const along = chosen.reduce((sum, box) => sum + Number(box.dataset.comments), 0);
    document.querySelector("#written-title").textContent = `고른 ${kind} ${chosen.length}개를 지울까요?`;
    document.querySelector("#written-says").textContent = comments
        ? "되살릴 수 없습니다. 답글이 달린 댓글은 내용만 지워지고 자리는 남습니다."
        : `${along ? `글에 달린 댓글 ${along}개도 함께 지워지고, ` : ""}되살릴 수 없습니다. 답글이 달린 글은 지우지 않고 남깁니다.`;
    errors.hidden = true;
    dialog.showModal();
});

confirm.addEventListener("click", async () => {
    confirm.disabled = true;
    try {
        const result = await request("delete", { method: "POST", json: { comments, ids: picked().map(box => Number(box.value)) } });
        window.adminNotice.reloadWith(`${kind} ${result.deleted}개를 지웠습니다.`
            + (result.kept ? ` ${result.kept}개는 남겼습니다: ${result.reasons.join(" ")}` : ""));
    } catch (error) {
        window.adminApi.showErrors(errors, error, { ids: kind });
        confirm.disabled = false;
    }
});

tell(); // The browser may have kept what was picked before a reload.
