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
        form.addEventListener("submit", async event => {
            event.preventDefault();
            const button = form.querySelector("button[type=submit]");
            const values = {};
            for (const field of form.elements) {
                if (field.name) {
                    values[field.name] = field.type === "checkbox" ? String(field.checked) : field.value;
                }
            }
            button.disabled = true;
            errors.hidden = true;
            try {
                await request(encodeURIComponent(form.dataset.game), { method: "PUT", json: values });
                window.adminNotice.reloadWith(`${form.dataset.label} 설정을 저장했습니다.`);
            } catch (error) {
                window.adminApi.showErrors(errors, error, labels);
            } finally {
                button.disabled = false;
            }
        });
    }
})();
