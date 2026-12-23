"use strict";

// The list leaves stack traces out (they are often several KB each): one is read when its row is first opened.
const stackTraces = window.adminApi.client("../api/admin/error-logs");
document.querySelectorAll(".error-stack-details").forEach(details => {
    let loaded = false;
    details.addEventListener("toggle", async () => {
        if (!details.open || loaded) {
            return;
        }
        loaded = true;
        const pre = details.querySelector(".error-stack");
        try {
            const body = await stackTraces(`${details.dataset.id}/stack-trace`);
            pre.textContent = body.stackTrace || "보관된 스택 트레이스가 없습니다.";
        } catch (error) {
            loaded = false;
            pre.textContent = "스택 트레이스를 불러오지 못했습니다. 다시 펼쳐 보세요.";
        }
    });
});
