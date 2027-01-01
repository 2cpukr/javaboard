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

    // The two settings below the list, saved together by the bar at the bottom.
    const footer = document.querySelector("#footer-form");
    window.adminSettingForms.add(footer, {
        send: () => request("footer", { method: "PUT", json: { footer: footer.elements.footer.value } }),
        done: "공통 아래 문구를 저장했습니다."
    });
    const notice = document.querySelector("#notice-form");
    const noticeWords = () => ({ subject: notice.elements.subject.value, body: notice.elements.body.value });
    window.adminSettingForms.add(notice, {
        send: () => request("consent-notice", { method: "PUT", json: noticeWords() }),
        done: "마케팅 동의 2년 안내를 저장했습니다."
    });

    // The reminder as its boxes stand, saved or not.
    const preview = document.querySelector("#notice-preview");
    preview.addEventListener("click", async () => {
        const dialog = document.querySelector("#notice-preview-dialog");
        preview.disabled = true;
        try {
            const written = await request("consent-notice/preview", { method: "POST", json: noticeWords() });
            dialog.querySelectorAll(".notice-preview-subject").forEach(line => { line.textContent = written.subject; });
            document.querySelector("#notice-preview-body").textContent = written.body;
            dialog.showModal();
        } catch (error) {
            if (error.fields) { // Only what was just written can be wrong, so the bar is there to tell it.
                window.adminApi.showErrors(document.querySelector("#settings-errors"), error, { subject: "제목", body: "본문" }, notice);
            } else {
                window.adminNotice.failed(error);
            }
        } finally {
            preview.disabled = false;
        }
    });
})();
