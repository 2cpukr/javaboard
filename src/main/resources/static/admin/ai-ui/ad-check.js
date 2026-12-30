"use strict";

// 광고 글 찾기: the day's limit (PUT settings), each AI's prompt and trying a post's words (ai-prompts.js).
(() => {
    const request = window.adminApi.client("../api/admin/ad-check");

    const settings = document.querySelector("#settings-form");
    window.adminApi.saveForm(settings, {
        errors: settings.querySelector("[role=alert]"),
        labels: { dailyLimit: "하루 한도" },
        send: () => request("settings", { method: "PUT", json: { dailyLimit: settings.elements.dailyLimit.value } }),
        done: "광고 글 찾기 설정을 저장했습니다."
    });

    window.aiPrompts.attach({
        request,
        trying: document.querySelector("#try-form"),
        labels: { title: "제목", text: "본문" },
        tried: fields => ({ title: fields.title.value, text: fields.text.value })
    });
})();
