"use strict";

// AI 설정: which model is asked (PUT choice), what each costs (PUT prices), and adding one (POST models) or taking one off the list (DELETE models).
(() => {
    const request = window.adminApi.client("../api/admin/ai");

    const choice = document.querySelector("#choice-form");
    window.adminSettingForms.add(choice, {
        send: values => request("choice", { method: "PUT", json: values }),
        done: "쓸 모델을 저장했습니다."
    });

    const prices = document.querySelector("#prices-form");
    window.adminSettingForms.add(prices, {
        send: () => request("prices", {
            method: "PUT",
            json: {
                prices: Object.fromEntries([...prices.querySelectorAll(".ai-row")].map(row => [row.dataset.model, {
                    input: prices.elements[`${row.dataset.model}-input`].value,
                    output: prices.elements[`${row.dataset.model}-output`].value
                }]))
            }
        }),
        done: "단가를 저장했습니다."
    });

    window.adminDialogs.editor({
        dialog: document.querySelector("#model-dialog"),
        title: document.querySelector("#model-title"),
        titles: { create: "모델 더하기" },
        createButton: "#open-create",
        editButtons: ".edit-model", // None: a model's prices are changed in the list.
        errors: document.querySelector("#model-errors"),
        submit: document.querySelector("#model-submit"),
        labels: { ai: "AI", name: "모델 이름", input: "입력 100만 토큰", output: "출력 100만 토큰" },
        fill() {},
        save: (id, fields) => request("models", {
            method: "POST",
            json: { ai: fields.ai.value, name: fields.name.value, input: fields.input.value, output: fields.output.value }
        }),
        doneMessage: fields => `${fields.name.value.trim()} 모델을 더했습니다. 위에서 고르면 씁니다.`
    });

    window.adminDialogs.confirmDelete({
        buttons: ".delete-model",
        action: id => request(`models?id=${encodeURIComponent(id)}`, { method: "DELETE" }),
        doneMessage: name => `${name} 모델을 지웠습니다.`
    });
})();
