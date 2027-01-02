"use strict";

// The settings dialog of admin/marketing.html (MarketingSettings): the common footer and the two-yearly consent reminder, saved
// together. The reminder can be previewed first, as its boxes stand. What is being written behind it stays; the footer
// shown there under the body follows what was saved.
(() => {
    const request = window.adminApi.client(document.querySelector("#content").dataset.api);
    const form = document.querySelector("#settings-form");
    const errors = document.querySelector("#settings-errors");
    const labels = { footer: "공통 아래 문구", subject: "제목", body: "본문" };
    const words = fields => ({ subject: fields.subject.value, body: fields.body.value });

    window.adminDialogs.loaded({
        buttons: "#open-settings",
        dialog: document.querySelector("#settings-dialog"),
        errors,
        submit: document.querySelector("#settings-submit"),
        labels,
        load: () => request("settings"),
        fill(fields, settings) {
            for (const name of Object.keys(labels)) {
                fields[name].value = settings[name];
            }
            document.querySelector("#marketing-form .marketing-footer").textContent = settings.footer;
        },
        save: (id, fields) => request("settings", { method: "PUT", json: { footer: fields.footer.value, ...words(fields) } }),
        doneMessage: () => "발송 설정을 저장했습니다."
    });

    const preview = document.querySelector("#notice-preview");
    preview.addEventListener("click", async () => {
        const dialog = document.querySelector("#notice-preview-dialog");
        preview.disabled = true;
        try {
            const written = await request("consent-notice/preview", { method: "POST", json: words(form.elements) });
            errors.hidden = true;
            dialog.querySelectorAll(".notice-preview-subject").forEach(line => { line.textContent = written.subject; });
            document.querySelector("#notice-preview-body").textContent = written.body;
            dialog.showModal();
        } catch (error) {
            window.adminApi.showErrors(errors, error, labels);
        } finally {
            preview.disabled = false;
        }
    });
})();
