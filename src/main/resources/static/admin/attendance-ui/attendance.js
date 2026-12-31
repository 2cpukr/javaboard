"use strict";

// The attendance admin screen: saves the settings form (PUT ../api/admin/attendance/settings).
(() => {
    const request = window.adminApi.client("../api/admin/attendance");

    window.adminSettingForms.add(document.querySelector("#attendance-settings"), {
        send: values => request("settings", { method: "PUT", json: values }),
        done: "출석체크 설정을 저장했습니다."
    });
})();
