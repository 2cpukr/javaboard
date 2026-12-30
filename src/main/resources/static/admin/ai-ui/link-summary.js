"use strict";

// 링크 요약: the settings (PUT settings), each AI's prompt and trying a link (ai-prompts.js).
(() => {
    const request = window.adminApi.client("../api/admin/link-summary");

    const settings = document.querySelector("#settings-form");
    window.adminApi.saveForm(settings, {
        errors: settings.querySelector("[role=alert]"),
        labels: { enabled: "링크 요약", detail: "한국어로 자세히 보기", dailyLimit: "하루 한도", excluded: "요약하지 않을 사이트", retryTimes: "다시 읽는 때" },
        send: () => request("settings", {
            method: "PUT",
            json: {
                enabled: settings.elements.enabled.checked, detail: settings.elements.detail.checked,
                dailyLimit: settings.elements.dailyLimit.value,
                excluded: settings.elements.excluded.value, retryTimes: settings.elements.retryTimes.value
            }
        }),
        done: "링크 요약 설정을 저장했습니다."
    });

    window.aiPrompts.attach({
        request,
        trying: document.querySelector("#try-form"),
        labels: { address: "시험할 링크" },
        tried: fields => ({ address: fields.address.value })
    });
})();
