"use strict";

// The web editor page: the checked features are saved together through PUT ../api/admin/editor.
const request = window.adminApi.client("../api/admin/editor");
const form = document.querySelector("#editor-policy-form");
const errors = document.querySelector("#editor-policy-errors");

window.adminApi.saveForm(form, {
    errors,
    labels: { allowed: "허용할 기능" },
    send: () => request("", {
        method: "PUT",
        json: { allowed: [...form.querySelectorAll("input[name=allowed]:checked")].map(box => box.value) }
    }),
    done: "웹편집기 설정을 저장했습니다."
});
