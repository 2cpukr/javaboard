"use strict";

// The reports page: the reasons box is saved through PUT ../api/admin/reports/reasons and then shows the list as
// stored (trimmed, repeats and "기타" left out) with its count. A status button saves its status through
// PUT ../api/admin/reports/{id}/status (for every report of the same post or comment), then the list reloads.
// 허위신고 marks one member's report through PUT ../api/admin/reports/{id}/false (a warning to them).
const request = window.adminApi.client("../api/admin/reports/reasons");
const reportsApi = window.adminApi.client("../api/admin/reports");
const statusErrors = document.querySelector("#status-errors");
const form = document.querySelector("#reasons-form");
const box = form.elements.reasons;
const count = document.querySelector("#reason-count");
const errors = document.querySelector("#reasons-errors");
const save = form.querySelector("button[type=submit]");
let stored = box.value;

box.addEventListener("input", () => {
    count.textContent = new Set(box.value.split(/\r?\n/).map(line => line.trim()).filter(Boolean)).size;
});

form.addEventListener("submit", async event => {
    event.preventDefault();
    save.disabled = true;
    errors.replaceChildren();
    errors.hidden = true;
    try {
        const saved = await request("", { method: "PUT", json: { reasons: box.value } });
        box.value = saved.reasons.join("\n");
        stored = box.value;
        count.textContent = saved.reasons.length;
        window.adminNotice.show("신고 항목을 저장했습니다.");
    } catch (error) {
        window.adminApi.showErrors(errors, error, { reasons: "신고 항목" });
    } finally {
        save.disabled = false;
    }
});

/** Saves what the pressed button says and loads the list again with what was done, or shows why not. */
async function change(button, address, json, done) {
    button.disabled = true;
    statusErrors.replaceChildren();
    statusErrors.hidden = true;
    try {
        window.adminNotice.reloadWith(done(await reportsApi(address, { method: "PUT", json })));
    } catch (error) {
        window.adminApi.showErrors(statusErrors, error);
        button.disabled = false;
    }
}

for (const button of document.querySelectorAll(".report-false-toggle")) {
    const falseReport = button.dataset.false === "true";
    button.addEventListener("click", () => change(button, `${button.closest(".report-reporter").dataset.id}/false`, { falseReport },
        () => falseReport ? "허위신고로 표시했습니다. 신고한 회원에게 경고가 기록됩니다." : "허위신고 표시를 풀었습니다."));
}
for (const button of document.querySelectorAll(".report-status-button")) {
    button.addEventListener("click", () => change(button, `${button.closest(".report-row").dataset.id}/status`,
        { status: button.dataset.status }, saved => `${saved.statusLabel}로 바꿨습니다.`));
}

// A post opens in a tab of its own, and deleting it there finishes its reports: back here the list is loaded again, unless
// the reasons box has something not saved yet.
let opened = false;
for (const link of document.querySelectorAll("a.report-summary")) {
    link.addEventListener("click", () => {
        opened = true;
    });
}
document.addEventListener("visibilitychange", () => {
    if (opened && document.visibilityState === "visible" && box.value === stored) {
        location.reload();
    }
});
