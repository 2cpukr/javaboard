"use strict";

// 링크 요약: the settings (PUT settings), each AI's prompt (PUT prompts/{ai}), and trying a link with the prompts as they
// stand in their boxes, saved or not (POST try): each AI's summary, or why there is none, comes under its prompt.
(() => {
    const request = window.adminApi.client("../api/admin/link-summary");

    const settings = document.querySelector("#settings-form");
    window.adminApi.saveForm(settings, {
        errors: settings.querySelector("[role=alert]"),
        labels: { enabled: "링크 요약", dailyLimit: "하루 한도", excluded: "요약하지 않을 사이트", retryTimes: "다시 읽는 때" },
        send: () => request("settings", {
            method: "PUT",
            json: {
                enabled: settings.elements.enabled.checked, dailyLimit: settings.elements.dailyLimit.value,
                excluded: settings.elements.excluded.value, retryTimes: settings.elements.retryTimes.value
            }
        }),
        done: "링크 요약 설정을 저장했습니다."
    });

    const prompts = [...document.querySelectorAll(".prompt-form")];
    for (const form of prompts) {
        const box = form.elements.prompt;
        window.adminApi.saveForm(form, {
            errors: form.querySelector("[role=alert]"),
            labels: { prompt: "프롬프트" },
            send: () => request(`prompts/${form.dataset.ai}`, { method: "PUT", json: { prompt: box.value } }),
            done: `${form.querySelector("h3").textContent} 프롬프트를 저장했습니다.`
        });
        form.querySelector("[data-first-prompt]").addEventListener("click", () => {
            box.value = box.dataset.first;
            box.focus();
        });
    }

    function show(form, result) {
        const place = form.querySelector(".try-result");
        const write = (name, text) => {
            const line = place.querySelector(`.try-${name}`);
            line.textContent = text ?? "";
            line.hidden = !text;
        };
        write("source", result.source);
        write("seconds", result.seconds && `${result.seconds}초`);
        write("title", result.title);
        write("summary", result.summary);
        write("failure", result.failure);
        place.hidden = false;
    }

    const trying = document.querySelector("#try-form");
    const button = trying.querySelector("button[type=submit]");
    const errors = trying.querySelector("[role=alert]");
    trying.addEventListener("submit", async event => {
        event.preventDefault();
        const label = button.textContent;
        button.disabled = true;
        button.textContent = "묻는 중...";
        errors.replaceChildren();
        errors.hidden = true;
        prompts.forEach(form => { form.querySelector(".try-result").hidden = true; });
        try {
            const results = await request("try", {
                method: "POST",
                json: {
                    address: trying.elements.address.value,
                    prompts: Object.fromEntries(prompts.map(form => [form.dataset.ai, form.elements.prompt.value]))
                }
            });
            results.forEach(result => show(prompts.find(form => form.dataset.ai === result.ai), result));
        } catch (error) {
            window.adminApi.showErrors(errors, error, { address: "시험할 링크" });
        } finally {
            button.disabled = false;
            button.textContent = label;
        }
    });
})();
