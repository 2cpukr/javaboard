"use strict";

// AI 링크 요약: the settings (PUT settings), each AI's prompt and trying a link (ai-prompts.js).
(() => {
    const request = window.adminApi.client("../api/admin/link-summary");

    const settings = document.querySelector("#settings-form");
    window.adminSettingForms.add(settings, {
        send: () => request("settings", {
            method: "PUT",
            json: {
                enabled: settings.elements.enabled.checked, model: settings.elements.model.value, detail: settings.elements.detail.checked,
                dailyLimit: settings.elements.dailyLimit.value,
                excluded: settings.elements.excluded.value, retryTimes: settings.elements.retryTimes.value,
                todayPage: settings.elements.todayPage.checked, todayHome: settings.elements.todayHome.checked, todaySidebar: settings.elements.todaySidebar.checked
            }
        }),
        done: "AI 링크 요약 설정을 저장했습니다."
    });

    window.aiPrompts.attach({
        request,
        trying: document.querySelector("#try-form"),
        labels: { address: "시험할 링크" },
        tried: fields => ({ address: fields.address.value })
    });
})();
