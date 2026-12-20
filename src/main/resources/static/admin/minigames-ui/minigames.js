"use strict";

// 미니 게임: each game's card sends all its settings (PUT /api/admin/minigames/{game}); the server saves the changed ones.
(() => {
    const request = window.adminApi.client("../api/admin/minigames");

    for (const form of document.querySelectorAll(".game-form")) {
        const errors = form.querySelector("[role=alert]");
        const labels = {};
        for (const field of form.elements) {
            const label = field.closest("label")?.querySelector("span")?.textContent;
            if (field.name && label) {
                labels[field.name] = label.trim();
            }
        }
        window.adminApi.saveForm(form, {
            errors,
            labels,
            send: () => {
                const values = {};
                for (const field of form.elements) {
                    if (field.name) {
                        values[field.name] = field.type === "checkbox" ? String(field.checked) : field.value;
                    }
                }
                return request(encodeURIComponent(form.dataset.game), { method: "PUT", json: values });
            },
            done: `${form.dataset.label} 설정을 저장했습니다.`
        });
    }
})();
