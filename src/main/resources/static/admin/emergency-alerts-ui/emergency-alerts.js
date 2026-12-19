"use strict";

// 긴급 알림: Telegram recipients (add, change, delete, test message) and the 스로틀링 급증 rules.
(() => {
    const request = window.adminApi.client("../api/admin/emergency-alerts");
    const labels = { name: "이름", chatId: "chat id", kinds: "받을 알림", rules: "조건", repeatMinutes: "다시 보내기까지" };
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
                fields.name.value = data.name;
                fields.chatId.value = data.chatId;
            }
        },
        save: (id, fields) => request(id ? `recipients/${encodeURIComponent(id)}` : "recipients", {
            method: id ? "PUT" : "POST",
            json: { name: fields.name.value, chatId: fields.chatId.value, kinds: checked(fields) }
        }),
        doneMessage: (fields, adding) => `${fields.name.value.trim()}을(를) ${adding ? "추가" : "수정"}했습니다.`
    });

    window.adminDialogs.confirmEach({
        buttons: ".delete-recipient",
        dialog: document.querySelector("#delete-dialog"),
        name: document.querySelector("#delete-name"),
        nameKey: "name",
        errors: document.querySelector("#delete-errors"),
        confirm: document.querySelector("#delete-confirm"),
        action: id => request(`recipients/${encodeURIComponent(id)}`, { method: "DELETE" }),
        doneMessage: name => `${name}을(를) 삭제했습니다.`
    });

    for (const button of document.querySelectorAll(".test-recipient")) {
        button.addEventListener("click", async () => {
            button.disabled = true;
            try {
                const result = await request(`recipients/${encodeURIComponent(button.dataset.id)}/test`, { method: "POST" });
                window.adminNotice.show(result.sent ? `${button.dataset.name}에게 시험 메시지를 보냈습니다.`
                    : `보내지 못했습니다: ${result.problem}`);
            } catch (error) {
                window.adminNotice.show(error.status ? error.message : window.adminApi.connectionError);
            } finally {
                button.disabled = false;
            }
        });
    }

    const form = document.querySelector("#rules-form");
    const errors = document.querySelector("#rules-errors");
    form.addEventListener("submit", async event => {
        event.preventDefault();
        const button = form.querySelector("button[type=submit]");
        button.disabled = true;
        errors.hidden = true;
        try {
            await request("rules", {
                method: "PUT",
                json: { rules: form.elements.rules.value, repeatMinutes: form.elements.repeatMinutes.value || 0 }
            });
            window.adminNotice.reloadWith("스로틀링 급증 조건을 저장했습니다.");
        } catch (error) {
            window.adminApi.showErrors(errors, error, labels);
        } finally {
            button.disabled = false;
        }
    });
})();
