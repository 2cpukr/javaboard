"use strict";

// Giving one member points (admin/points.html, #grant-dialog); a negative number takes them. On a history opened by a
// member's id the page knows the nickname only masked: it is the field's hint, and left empty the id is sent.
(() => {
    const request = window.adminApi.client("../api/admin/points");
    const dialog = document.querySelector("#grant-dialog");
    const form = document.querySelector("#grant-form");
    const errors = document.querySelector("#grant-errors");
    const submit = document.querySelector("#grant-submit");
    const labels = { nickname: "닉네임", points: "포인트", reason: "사유" };

    document.querySelector("#open-grant").addEventListener("click", () => {
        form.reset();
        form.elements.nickname.value = dialog.dataset.member ?? "";
        form.elements.nickname.placeholder = dialog.dataset.shown ?? "";
        errors.hidden = true;
        dialog.showModal();
    });

    window.adminApi.saveForm(form, {
        button: submit,
        errors,
        labels,
        send: () => {
            const points = form.elements.points.value.trim();
            return request("grants", {
                method: "POST",
                json: {
                    nickname: form.elements.nickname.value.trim(),
                    memberId: dialog.dataset.memberId ? Number(dialog.dataset.memberId) : null,
                    points: points === "" ? null : Number(points),
                    reason: form.elements.reason.value
                }
            });
        },
        done: result => `${result.nickname}: ${result.points > 0 ? "+" : ""}${result.points}점 (보유 ${result.balance}점)`
    });
})();
