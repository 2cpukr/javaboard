"use strict";

// The Cloudflare Turnstile part of the bot block page, saved through PUT ../api/admin/bot-block/turnstile. The secret
// key box is sent only when something was typed (empty keeps the saved key, which is never shown).
(() => {
    const request = window.adminApi.client("../api/admin/bot-block/turnstile");
    const form = document.querySelector("#turnstile-form");
    if (!form) {
        return;
    }
    window.adminSettingForms.add(form, {
        send: () => request("", {
            method: "PUT",
            json: {
                enabled: form.elements.enabled.checked,
                siteKey: form.elements.siteKey.value,
                secretKey: form.elements.secretKey.value,
                places: [...form.querySelectorAll(".turnstile-place:checked")].map(box => box.value),
                passHours: form.elements.passHours.value,
                exemptAgents: form.elements.exemptAgents.value,
                failOpenPlaces: [...form.querySelectorAll(".turnstile-fail-open:checked")].map(box => box.value),
                failOpenMinutes: form.elements.failOpenMinutes.value,
                siteWhenBusy: form.elements.siteWhenBusy.checked
            }
        }),
        done: "Cloudflare Turnstile 설정을 저장했습니다."
    });
})();
