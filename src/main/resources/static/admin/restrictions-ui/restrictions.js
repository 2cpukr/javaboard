"use strict";

// 이용 제한: the three switches with their notice and end, saved together (PUT /api/admin/restrictions).
(() => {
    const request = window.adminApi.client("../api/admin/restrictions");
    const form = document.querySelector("#restrictions-form");

    window.adminSettingForms.add(form, {
        send: () => {
            const { signupClosed, readOnly, memberSignInClosed, notice, endsAt, opensItself } = form.elements;
            return request("", {
                method: "PUT",
                json: {
                    signupClosed: signupClosed.checked, readOnly: readOnly.checked, memberSignInClosed: memberSignInClosed.checked,
                    notice: notice.value, endsAt: endsAt.value, opensItself: opensItself.checked
                }
            });
        },
        done: "이용 제한을 저장했습니다."
    });
})();
