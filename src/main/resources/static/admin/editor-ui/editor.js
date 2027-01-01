"use strict";

// The web editor page: the features switched on and the size of a picture are saved together through PUT ../api/admin/editor.
const request = window.adminApi.client("../api/admin/editor");
const form = document.querySelector("#editor-policy-form");

window.adminSettingForms.add(form, {
    send: () => request("", {
        method: "PUT",
        json: {
            allowed: [...form.querySelectorAll("input[name=allowed]:checked")].map(box => box.value),
            imageMaxMb: form.elements.imageMaxMb.value
        }
    }),
    done: "웹편집기 설정을 저장했습니다."
});
