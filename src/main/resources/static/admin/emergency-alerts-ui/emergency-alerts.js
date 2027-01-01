"use strict";

// 긴급 알림: the recipients (add, change, delete, test mail) and when alerts are sent.
(() => {
    const request = window.adminApi.client("../api/admin/emergency-alerts");
    const labels = { email: "이메일", kinds: "받을 알림" };
    const checked = fields => [...fields].filter(field => field.name === "kinds" && field.checked).map(field => field.value);

    window.adminDialogs.editor({
        dialog: document.querySelector("#recipient-dialog"),
        title: document.querySelector("#recipient-title"),
        titles: { create: "받는 사람 추가", edit: "받는 사람 수정" },
        createButton: "#open-create",
        editButtons: ".edit-recipient",
        errors: document.querySelector("#recipient-errors"),
        submit: document.querySelector("#recipient-submit"),
        labels,
        fill(fields, data) {
            const kinds = data?.kinds ? data.kinds.split(",") : [];
            for (const field of fields) {
                if (field.name === "kinds") {
                    field.checked = kinds.includes(field.value);
                }
            }
            if (data) {
                fields.email.value = data.email;
            }
        },
        save: (id, fields) => request(id ? `recipients/${encodeURIComponent(id)}` : "recipients", {
            method: id ? "PUT" : "POST",
            json: { email: fields.email.value, kinds: checked(fields) }
        }),
        doneMessage: (fields, adding) => `${fields.email.value.trim()}을(를) ${adding ? "추가" : "수정"}했습니다.`
    });

    window.adminDialogs.confirmDelete({
        buttons: ".delete-recipient",
        action: id => request(`recipients/${encodeURIComponent(id)}`, { method: "DELETE" }),
        doneMessage: name => `${name}을(를) 삭제했습니다.`
    });

    for (const button of document.querySelectorAll(".test-recipient")) {
        button.addEventListener("click", async () => {
            button.disabled = true;
            try {
                const result = await request(`recipients/${encodeURIComponent(button.dataset.id)}/test`, { method: "POST" });
                window.adminNotice.show(result.sent ? `${button.dataset.name}에게 시험 메일을 보냈습니다.`
                    : `보내지 못했습니다: ${result.problem}`);
            } catch (error) {
                window.adminNotice.failed(error);
            } finally {
                button.disabled = false;
            }
        });
    }

    window.adminSettingForms.add(document.querySelector("#alert-settings"), {
        send: values => request("settings", { method: "PUT", json: values }),
        done: "알리는 기준을 저장했습니다."
    });
})();
