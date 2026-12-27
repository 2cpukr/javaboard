"use strict";

// 미니 게임: each game's card sends all its settings (PUT /api/admin/minigames/{game}); the server saves the changed ones.
(() => {
    const request = window.adminApi.client("../api/admin/minigames");

    const calm = ["border-slate-200", "bg-slate-50", "text-slate-700"];
    const warning = ["border-amber-200", "bg-amber-50", "text-amber-800"];

    // What a betting game pays back on average with the numbers typed now (MiniGameSettings.payback). Counted in tenths,
    // so 2.5 + 1.5 + 1 is exactly 5.
    function showPayback(form, box) {
        const value = (name) => form.elements[name].value === "" ? NaN : Number(form.elements[name].value);
        const results = value(box.dataset.results);
        const times = box.dataset.times.split(" ").map((name) => Math.round(value(name) * 10));
        box.hidden = !(results >= times.length) || times.some((tenths) => !(tenths >= 0));
        if (box.hidden) {
            return;
        }
        const back = times.reduce((sum, tenths) => sum + tenths, 0) * 10 / results;
        const wins = times.filter((tenths) => tenths > 10).length * 100 / results;
        const number = (amount) => String(Math.round(amount * 10) / 10);
        const trend = back > 100 ? "할수록 포인트가 늘어납니다." : back < 100 ? "할수록 포인트가 줄어듭니다." : "포인트가 그대로입니다.";
        box.textContent = `100점을 걸면 평균 ${number(back)}점을 돌려줍니다. ${trend} 건 것보다 더 받는 판은 ${number(wins)}%입니다.`;
        calm.forEach((name) => box.classList.toggle(name, back <= 100));
        warning.forEach((name) => box.classList.toggle(name, back > 100));
    }

    for (const form of document.querySelectorAll(".game-form")) {
        const payback = form.querySelector(".game-payback");
        if (payback) {
            form.addEventListener("input", () => showPayback(form, payback));
            showPayback(form, payback);
        }
        const errors = form.querySelector("[role=alert]");
        const labels = {};
        for (const field of form.elements) {
            const label = field.labels?.[0]?.querySelector("span")?.textContent;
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
