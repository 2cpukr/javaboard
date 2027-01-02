"use strict";

// "모음" (admin/site-collections.html): puts members among the 모음 관리자 and takes them out.
(() => {
    const request = window.adminApi.client("../api/admin/site-collections/managers");
    const form = document.querySelector("#add-manager");

    window.adminApi.saveForm(form, {
        errors: document.querySelector("#manager-errors"),
        labels: { member: "닉네임 또는 아이디" },
        send: () => request("", { method: "POST", json: { member: form.elements.member.value } }),
        done: "모음 관리자로 넣었습니다."
    });
    window.adminDialogs.confirmEach({
        buttons: ".remove-manager",
        dialog: document.querySelector("#remove-dialog"),
        name: document.querySelector("#remove-name"),
        nameKey: "name",
        errors: document.querySelector("#remove-errors"),
        confirm: document.querySelector("#remove-confirm"),
        action: id => request(encodeURIComponent(id), { method: "DELETE" }),
        doneMessage: name => `${name} 님을 모음 관리자에서 뺐습니다.`
    });
})();
