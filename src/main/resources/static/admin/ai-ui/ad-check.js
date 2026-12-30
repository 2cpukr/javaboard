"use strict";

// 광고 글 찾기: the day's limit and the scores (PUT settings), each AI's prompt and trying a post's words (ai-prompts.js).
(() => {
    const request = window.adminApi.client("../api/admin/ad-check");

    const settings = document.querySelector("#settings-form");
    window.adminApi.saveForm(settings, {
        errors: settings.querySelector("[role=alert]"),
        labels: { dailyLimit: "하루 한도", reportScore: "신고 관리에 올릴 점수", secretScore: "비밀글로 바꿀 점수" },
        send: () => request("settings", { method: "PUT", json: Object.fromEntries(["dailyLimit", "reportScore", "secretScore"].map(name => [name, settings.elements[name].value])) }),
        done: "광고 글 찾기 설정을 저장했습니다."
    });

    window.aiPrompts.attach({
        request,
        trying: document.querySelector("#try-form"),
        labels: { title: "제목", text: "본문" },
        tried: fields => ({ title: fields.title.value, text: fields.text.value })
    });
})();
