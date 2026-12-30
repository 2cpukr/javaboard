"use strict";

// The attendance admin screen: saves the settings form (PUT ../api/admin/attendance/settings) and deletes greetings
// (DELETE ../api/admin/attendance/{id}; the member keeps the points).
(() => {
    const request = window.adminApi.client("../api/admin/attendance");
    const form = document.querySelector("#attendance-settings");
    const numbers = ["minPoints", "maxPoints", "minLength", "maxLength", "multiplier", "streakDays", "streakBonus",
        "pageSize"];

    window.adminSettingForms.add(form, {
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
