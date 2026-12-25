"use strict";

// The attendance admin screen: saves the settings form (PUT ../api/admin/attendance/settings) and deletes greetings
// (DELETE ../api/admin/attendance/{id}; the member keeps the points).
(() => {
    const request = window.adminApi.client("../api/admin/attendance");
    const form = document.querySelector("#attendance-settings");
    const errors = document.querySelector("#attendance-errors");
    const labels = {
        enabled: "사용", minPoints: "랜덤 포인트 최소", maxPoints: "랜덤 포인트 최대", minLength: "덕담 최소 글자수",
        maxLength: "덕담 최대 글자수", multiplier: "글자수 맞춤 배수", arrivalBonuses: "선착순 보너스", streakDays: "연속 출석 일수",
        streakBonus: "연속 출석 보너스", pageSize: "덕담 목록 수"
    };
    const numbers = ["minPoints", "maxPoints", "minLength", "maxLength", "multiplier", "streakDays", "streakBonus",
        "pageSize"];

    window.adminApi.saveForm(form, {
        errors,
        labels,
        send: () => {
            const json = { enabled: form.elements.enabled.checked, arrivalBonuses: form.elements.arrivalBonuses.value };
            for (const name of numbers) {
                json[name] = form.elements[name].value === "" ? -1 : Number(form.elements[name].value);
            }
            return request("settings", { method: "PUT", json });
        },
        done: "출석체크 설정을 저장했습니다."
    });

    window.adminDialogs.confirmDelete({
        buttons: ".delete-greeting",
        action: id => request(encodeURIComponent(id), { method: "DELETE" }),
        doneMessage: name => `${name}님의 덕담을 지웠습니다.`
    });
})();
