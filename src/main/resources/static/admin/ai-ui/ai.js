"use strict";

// AI 설정: which AI is asked (PUT choice) and what each costs (PUT prices).
(() => {
    const request = window.adminApi.client("../api/admin/ai");

    const choice = document.querySelector("#choice-form");
    window.adminSettingForms.add(choice, {
        send: values => request("choice", { method: "PUT", json: values }),
        done: "쓸 AI를 저장했습니다."
    });

    const prices = document.querySelector("#prices-form");
    window.adminSettingForms.add(prices, {
        send: () => request("prices", {
            method: "PUT",
            json: {
                prices: Object.fromEntries([...prices.querySelectorAll(".ai-row")].map(row => [row.dataset.ai, {
                    input: prices.elements[`${row.dataset.ai}-input`].value,
                    output: prices.elements[`${row.dataset.ai}-output`].value
                }]))
            }
        }),
        done: "단가를 저장했습니다."
    });
})();
