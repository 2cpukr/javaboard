"use strict";

// AI 광고 글 찾기: the model, whether photos and comments are looked at, the day's limit, the scores and whose posts are not looked at (PUT settings), each AI's prompt and trying a post's words (ai-prompts.js).
(() => {
    const request = window.adminApi.client("../api/admin/ad-check");

    const settings = document.querySelector("#settings-form");
    window.adminSettingForms.add(settings, {
        send: () => request("settings", { method: "PUT", json: {
            photos: settings.elements.photos.checked, comments: settings.elements.comments.checked,
            ...Object.fromEntries(["model", "dailyLimit", "reportScore", "secretScore", "skipDays", "skipPosts"].map(name => [name, settings.elements[name].value])),
            pause: { on: settings.elements.pause.checked, first: settings.elements.pauseFirst.value, second: settings.elements.pauseSecond.value,
                third: settings.elements.pauseThird.value, days: settings.elements.pauseDays.value }
        } }),
        done: "AI 광고 글 찾기 설정을 저장했습니다."
    });

    window.aiPrompts.attach({
        request,
        trying: document.querySelector("#try-form"),
        labels: { title: "제목", text: "본문" },
        tried: fields => ({ title: fields.title.value, text: fields.text.value })
    });
})();
