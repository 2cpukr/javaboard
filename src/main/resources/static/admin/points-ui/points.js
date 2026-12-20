"use strict";

// Giving one member points (admin/points.html, #grant-dialog); a negative number takes them.
(() => {
    const request = window.adminApi.client("../api/admin/points");
    const dialog = document.querySelector("#grant-dialog");
    const form = document.querySelector("#grant-form");
    const errors = document.querySelector("#grant-errors");
    const submit = document.querySelector("#grant-submit");
    const labels = { username: "회원 아이디", points: "포인트", reason: "사유" };

    document.querySelector("#open-grant").addEventListener("click", () => {
        form.reset();
        form.elements.username.value = dialog.dataset.member ?? "";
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
                    username: form.elements.username.value.trim(),
                    points: points === "" ? null : Number(points),
                    reason: form.elements.reason.value
                }
            });
        },
        done: result => `${result.username}: ${result.points > 0 ? "+" : ""}${result.points}점 (보유 ${result.balance}점)`
    });
})();
