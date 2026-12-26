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
    const form = dialog.querySelector("form");
    const errors = dialog.querySelector("#site-notice-errors");
    const submit = dialog.querySelector("#site-notice-submit");
    const off = dialog.querySelector("#site-notice-off");
    const labels = { startsAt: "시작", endsAt: "끝" };
    let articleId = null;

    const save = async (body, done, button) => {
        button.disabled = true;
        try {
            await request(`${articleId}/siteNotice`, { method: "PUT", json: body });
            window.adminDialogs.finish(dialog, done);
        } catch (error) {
            window.adminApi.showErrors(errors, error, labels);
        } finally {
            button.disabled = false;
        }
    };
    for (const button of section.querySelectorAll(".site-notice-edit")) {
        button.addEventListener("click", () => {
            articleId = button.dataset.id;
            form.reset();
            form.elements.startsAt.value = button.dataset.starts || "";
            form.elements.endsAt.value = button.dataset.ends || "";
            window.javaboardWhen.show(dialog.querySelector("[data-when]"));
            dialog.querySelector("#site-notice-article").textContent = button.dataset.title;
            off.hidden = button.dataset.site !== "true";
            errors.hidden = true;
            window.adminDialogs.open(dialog);
        });
    }
    form.addEventListener("submit", event => {
        event.preventDefault();
        save({ siteNotice: true, startsAt: form.elements.startsAt.value, endsAt: form.elements.endsAt.value },
            "전체 공지를 저장했습니다.", submit);
    });
    off.addEventListener("click", () => save({ siteNotice: false }, "전체 공지를 해제했습니다.", off));
})();
