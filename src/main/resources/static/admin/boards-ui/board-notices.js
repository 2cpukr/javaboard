"use strict";

// A board's notices (admin/board-notices.html): each switch (공지로 / 공지 해제, 비밀글로 / 비밀글 해제) saves its
// field (data-switch) as data-value and reloads with data-done. 전체 공지로 / 기간·해제 opens #site-notice-dialog for
// the start and end (blank: at once, until taken down) and, when it is one already, taking it down.
(() => {
    const section = document.querySelector("#board-notices");
    if (!section) {
        return;
    }
    const request = window.adminApi.client(section.dataset.api);
    for (const button of section.querySelectorAll("[data-switch]")) {
        button.addEventListener("click", async () => {
            const field = button.dataset.switch;
            button.disabled = true;
            try {
                await request(`${button.dataset.id}/${field}`, { method: "PUT", json: { [field]: button.dataset.value === "true" } });
                window.adminNotice.reloadWith(button.dataset.done);
            } catch (error) {
                window.alert(error.status ? error.message : window.adminApi.connectionError);
                button.disabled = false;
            }
        });
    }

    const dialog = document.querySelector("#site-notice-dialog");
    const errors = dialog.querySelector("#site-notice-errors");
    const off = dialog.querySelector("#site-notice-off");
    const siteNotice = (id, json) => request(`${id}/siteNotice`, { method: "PUT", json });

    window.adminDialogs.editor({
        dialog,
        title: dialog.querySelector("#site-notice-title"),
        titles: { edit: "전체 공지" },
        editButtons: ".site-notice-edit",
        errors,
        submit: dialog.querySelector("#site-notice-submit"),
        labels: { startsAt: "시작", endsAt: "끝" },
        fill(fields, data) {
            fields.startsAt.value = data.starts ?? "";
            fields.endsAt.value = data.ends ?? "";
            window.javaboardWhen.show(dialog.querySelector("[data-when]"));
            dialog.querySelector("#site-notice-article").textContent = data.title;
            off.hidden = data.site !== "true";
            off.dataset.id = data.id;
        },
        save: (id, fields) => siteNotice(id, { siteNotice: true, startsAt: fields.startsAt.value, endsAt: fields.endsAt.value }),
        doneMessage: () => "전체 공지를 저장했습니다."
    });
    off.addEventListener("click", async () => {
        off.disabled = true;
        try {
            await siteNotice(off.dataset.id, { siteNotice: false });
            window.adminDialogs.finish(dialog, "전체 공지를 해제했습니다.");
        } catch (error) {
            window.adminApi.showErrors(errors, error);
        } finally {
            off.disabled = false;
        }
    });
})();
