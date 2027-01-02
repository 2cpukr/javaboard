"use strict";

// AI로 쓴 글·댓글: the rows picked are deleted together through POST ../../api/admin/mcp/written/delete, after a question that
// says how many comments go with them. "찾은 글 모두 지우기" deletes everything the conditions find through .../delete-found, a
// step at a time, once the number of them is typed; closing its dialog stops after the step under way. What could not be deleted is told in the notice of the reloaded page.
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

function done({ deleted, kept, reasons }, stopped = false) {
    window.adminNotice.reloadWith(`${stopped ? "멈췄습니다. " : ""}${kind} ${deleted}개를 지웠습니다.`
        + (kept ? ` ${kept}개는 남겼습니다: ${reasons.join(" ")}` : ""));
}

const stays = comments ? "답글이 달린 댓글은 내용만 지워지고 자리는 남습니다." : "답글이 달린 글은 지우지 않고 남깁니다.";

button?.addEventListener("click", () => {
    const chosen = picked();
    const along = chosen.reduce((sum, box) => sum + Number(box.dataset.comments), 0);
    document.querySelector("#written-title").textContent = `고른 ${kind} ${chosen.length}개를 지울까요?`;
    document.querySelector("#written-says").textContent = comments
        ? `되살릴 수 없습니다. ${stays}`
        : `${along ? `글에 달린 댓글 ${along}개도 함께 지워지고, ` : ""}되살릴 수 없습니다. ${stays}`;
    errors.hidden = true;
    window.adminDialogs.ask(dialog, button, confirm);
});

confirm.addEventListener("click", async () => {
    confirm.disabled = true;
    try {
        const result = await request("delete", { method: "POST", json: { comments, ids: picked().map(box => Number(box.value)) } });
        done(result);
    } catch (error) {
        window.adminApi.showErrors(errors, error, { ids: kind });
        confirm.disabled = false;
    }
});

const found = document.querySelector("#written-found");
if (found) {
    const { count, app, board, member, from, to } = found.dataset;
    const foundDialog = document.querySelector("#found-dialog");
    const typed = document.querySelector("#found-typed");
    const all = document.querySelector("#found-confirm");
    const progress = document.querySelector("#found-progress");
    const foundErrors = document.querySelector("#found-errors");
    // The newest one there was when the page was made: what was written after it stays.
    const newest = Number(table.dataset.newest);
    const filter = { comments, app: app || null, board: board || null, member, from: from || null, to: to || null };
    let running = false;

    found.addEventListener("click", () => {
        document.querySelector("#found-title").textContent = `찾은 ${kind} ${count}개를 모두 지울까요?`;
        document.querySelector("#found-says").textContent = `이 쪽에 안 보이는 것까지 지금 조건에 맞는 ${kind}을 모두 지웁니다. `
            + `${comments ? "" : "글에 달린 댓글도 함께 지워지고, "}되살릴 수 없습니다. ${stays}`;
        document.querySelector("#found-label").textContent = `확인을 위해 지울 수(${count})를 입력하세요`;
        typed.value = "";
        all.disabled = true;
        progress.textContent = "";
        foundErrors.hidden = true;
        foundDialog.showModal();
    });
    typed.addEventListener("input", () => { all.disabled = running || typed.value.trim() !== count; });
    all.addEventListener("click", async () => {
        running = true;
        all.disabled = true;
        typed.disabled = true;
        foundErrors.hidden = true;
        const sum = { deleted: 0, kept: 0, reasons: [] };
        let below = newest + 1;
        try {
            while (below !== null && foundDialog.open) {
                progress.textContent = `지우는 중 ${sum.deleted + sum.kept} / ${count} (창을 닫으면 멈춥니다)`;
                const step = await request("delete-found", { method: "POST", json: { filter, below } });
                sum.deleted += step.result.deleted;
                sum.kept += step.result.kept;
                sum.reasons = [...new Set([...sum.reasons, ...step.result.reasons])];
                below = step.below;
            }
            done(sum, below !== null);
        } catch (error) {
            running = false;
            typed.disabled = false;
            all.disabled = false; // The same again goes on with what is left.
            progress.textContent = sum.deleted ? `${sum.deleted}개를 지운 뒤 멈췄습니다.` : "";
            window.adminApi.showErrors(foundErrors, error, {});
        }
    });
}

tell(); // The browser may have kept what was picked before a reload.
