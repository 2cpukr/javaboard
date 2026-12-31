"use strict";

// The attendance admin screen: saves the settings form (PUT ../api/admin/attendance/settings) and deletes greetings
// (DELETE ../api/admin/attendance/{id}; the member keeps the points).
(() => {
    const request = window.adminApi.client("../api/admin/attendance");

    window.adminSettingForms.add(document.querySelector("#attendance-settings"), {
        send: values => request("settings", { method: "PUT", json: values }),
        done: "출석체크 설정을 저장했습니다."
    });

    window.adminDialogs.confirmDelete({
        buttons: ".delete-greeting",
        action: id => request(encodeURIComponent(id), { method: "DELETE" }),
        doneMessage: name => `${name}님의 덕담을 지웠습니다.`
    });
})();
