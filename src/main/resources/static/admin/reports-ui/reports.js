"use strict";

// The reports page: the reasons box is saved through PUT ../api/admin/reports/reasons and then shows the list as
// stored (trimmed, repeats and "기타" left out) with its count. Each report's status is saved through
// PUT ../api/admin/reports/{id}/status (every report of the same post or comment changes), then the list reloads.
// 허위신고 marks one report through PUT ../api/admin/reports/{id}/false (a warning to its reporter).
const request = window.adminApi.client("../api/admin/reports/reasons");
const reportsApi = window.adminApi.client("../api/admin/reports");
const statusErrors = document.querySelector("#status-errors");
const form = document.querySelector("#reasons-form");
const box = form.elements.reasons;
const count = document.querySelector("#reason-count");
const errors = document.querySelector("#reasons-errors");
const save = form.querySelector("button[type=submit]");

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
        count.textContent = saved.reasons.length;
        window.adminNotice.show("신고 항목을 저장했습니다.");
    } catch (error) {
        window.adminApi.showErrors(errors, error, { reasons: "신고 항목" });
    } finally {
        save.disabled = false;
    }
});

document.querySelectorAll(".report-row").forEach(row => {
    const falseButton = row.querySelector(".report-false-toggle");
    falseButton.addEventListener("click", async () => {
        const marking = falseButton.dataset.false === "true";
        falseButton.disabled = true;
        statusErrors.replaceChildren();
        statusErrors.hidden = true;
        try {
            await reportsApi(`${row.dataset.id}/false`, { method: "PUT", json: { falseReport: marking } });
            window.adminNotice.reloadWith(marking ? "허위신고로 표시했습니다. 신고한 회원에게 경고가 기록됩니다." : "허위신고 표시를 풀었습니다.");
        } catch (error) {
            window.adminApi.showErrors(statusErrors, error);
            falseButton.disabled = false;
        }
    });
    const select = row.querySelector(".report-status-select");
    const button = row.querySelector(".report-status-save");
    button.addEventListener("click", async () => {
        button.disabled = true;
        statusErrors.replaceChildren();
        statusErrors.hidden = true;
        try {
            const saved = await reportsApi(`${row.dataset.id}/status`, { method: "PUT", json: { status: select.value } });
            window.adminNotice.reloadWith(`신고 ${saved.reports}건을 '${saved.statusLabel}'(으)로 바꿨습니다.`);
        } catch (error) {
            window.adminApi.showErrors(statusErrors, error);
            button.disabled = false;
        }
    });
});
