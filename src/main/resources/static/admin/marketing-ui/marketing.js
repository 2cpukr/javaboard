"use strict";

// The marketing mailings (admin/marketing.html): canceling one that has not started, stopping one being sent, taking
// back what one sent (the queue removes it), deleting one that ended, and saving the common footer and the two-yearly consent reminder,
// which can be previewed first.
(() => {
    const request = window.adminApi.client(document.querySelector("#content").dataset.api);

    // Each row button opens its dialog (#<kind>-dialog, -name, -errors, -confirm) and calls the API on confirm.
    const confirmEach = (kind, action, doneMessage) => window.adminDialogs.confirmEach({
        buttons: `.${kind}-campaign`,
        dialog: document.querySelector(`#${kind}-dialog`),
        name: document.querySelector(`#${kind}-name`),
        nameKey: "name",
        errors: document.querySelector(`#${kind}-errors`),
        confirm: document.querySelector(`#${kind}-confirm`),
        action,
        doneMessage
    });
    confirmEach("cancel", id => request(encodeURIComponent(id) + "/cancel", { method: "POST" }),
        name => `'${name}' 발송을 취소했습니다.`);
    confirmEach("stop", id => request(encodeURIComponent(id) + "/stop", { method: "POST" }),
        name => `'${name}' 발송을 중지했습니다.`);
    confirmEach("recall", id => request(encodeURIComponent(id) + "/recall", { method: "POST" }),
        name => `'${name}' 발송 회수를 시작했습니다. 큐가 곧 지웁니다.`);
    confirmEach("delete", id => request(encodeURIComponent(id), { method: "DELETE" }),
        name => `'${name}' 발송을 삭제했습니다.`);

    // A settings form (#<kind>-form, -errors, -submit) saved with PUT <path>.
    function saveForm(kind, path, json, labels, doneMessage) {
        const form = document.querySelector(`#${kind}-form`);
        const errors = document.querySelector(`#${kind}-errors`);
        const save = document.querySelector(`#${kind}-submit`);
        form.addEventListener("submit", async event => {
            event.preventDefault();
            save.disabled = true;
            try {
                await request(path, { method: "PUT", json: json(form) });
                window.adminNotice.reloadWith(doneMessage);
            } catch (error) {
                window.adminApi.showErrors(errors, error, labels);
                save.disabled = false;
            }
        });
    }
    saveForm("footer", "footer", form => ({ footer: form.elements.footer.value }), { footer: "공통 아래 문구" },
        "공통 아래 문구를 저장했습니다.");
    const noticeWords = form => ({ subject: form.elements.subject.value, body: form.elements.body.value });
    const noticeLabels = { subject: "제목", body: "본문" };
    saveForm("notice", "consent-notice", noticeWords, noticeLabels, "마케팅 동의 2년 안내를 저장했습니다.");

    // The reminder as its boxes stand, saved or not.
    const preview = document.querySelector("#notice-preview");
    preview.addEventListener("click", async () => {
        const errors = document.querySelector("#notice-errors");
        const dialog = document.querySelector("#notice-preview-dialog");
        preview.disabled = true;
        try {
            const notice = await request("consent-notice/preview", { method: "POST", json: noticeWords(preview.form) });
            errors.hidden = true;
            dialog.querySelectorAll(".notice-preview-subject").forEach(line => { line.textContent = notice.subject; });
            document.querySelector("#notice-preview-body").textContent = notice.body;
            dialog.showModal();
        } catch (error) {
            window.adminApi.showErrors(errors, error, noticeLabels);
        } finally {
            preview.disabled = false;
        }
    });
})();
