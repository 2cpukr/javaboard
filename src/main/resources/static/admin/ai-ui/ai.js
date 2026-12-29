"use strict";

// AI 설정: which AI is asked (PUT choice) and what each costs (PUT prices).
(() => {
    const request = window.adminApi.client("../api/admin/ai");

    const choice = document.querySelector("#choice-form");
    window.adminApi.saveForm(choice, {
        errors: choice.querySelector("[role=alert]"),
        labels: { first: "먼저 쓸 AI", second: "안 될 때 대신 쓸 AI" },
        send: () => request("choice", {
            method: "PUT", json: { first: choice.elements.first.value, second: choice.elements.second.value }
        }),
        done: "쓸 AI를 저장했습니다."
    });

    const prices = document.querySelector("#prices-form");
    window.adminApi.saveForm(prices, {
        errors: prices.querySelector("[role=alert]"),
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
