"use strict";

// 메일 설정: the SMTP server (PUT server), a test mail (POST test, waits for the server), email verification with
// its template (PUT verification) and the members' other mails (PUT templates/{id}). Each form sends its fields as
// JSON and shows errors inside itself. "미리보기" shows a mail as its boxes stand, saved or not (POST
// templates/{id}/preview), and sends that same mail as a test from the dialog (POST templates/{id}/test).
(() => {
    const request = window.adminApi.client("../api/admin/mail");
    const labels = {
        host: "서버 주소", port: "포트", username: "아이디", security: "연결 보안", from: "보내는 주소", siteUrl: "사이트 주소",
        to: "받을 주소", enabled: "가입 이메일 인증", hours: "링크 유효 시간",
        subject: "메일 제목", body: "메일 본문"
    };

    /** Runs what a form's button does, with the button off meanwhile and errors shown inside the form. */
    async function run(form, button, action) {
        const errors = form.querySelector("[role=alert]");
        button.disabled = true;
        errors.replaceChildren();
        errors.hidden = true;
        try {
            await action();
        } catch (error) {
            window.adminApi.showErrors(errors, error, labels);
        } finally {
            button.disabled = false;
        }
    }

    function settings(form, path, values, done) {
        window.adminApi.saveForm(form, {
            errors: form.querySelector("[role=alert]"),
            labels,
            send: () => request(path, { method: "PUT", json: values(form.elements) }),
            done
        });
    }

    settings(document.querySelector("#server-form"), "server", fields => ({
        host: fields.host.value, port: fields.port.value || 0, username: fields.username.value,
        security: fields.security.value, from: fields.from.value, siteUrl: fields.siteUrl.value
    }), "메일 서버 설정을 저장했습니다.");

    const testForm = document.querySelector("#test-form");
    testForm.addEventListener("submit", event => {
        event.preventDefault();
        run(testForm, testForm.querySelector("button[type=submit]"), async () => {
            const to = testForm.elements.to.value;
            await request("test", { method: "POST", json: { to } });
            window.adminNotice.show(`테스트 메일을 ${to.trim()}(으)로 보냈습니다.`);
        });
    });

    settings(document.querySelector("#verification-form"), "verification", fields => ({
        enabled: fields.enabled.checked, hours: fields.hours.value,
        subject: fields.subject.value, body: fields.body.value
    }), "가입 이메일 인증 설정을 저장했습니다.");

    for (const form of document.querySelectorAll(".template-form")) {
        settings(form, `templates/${form.dataset.template}`, fields => ({
            subject: fields.subject.value, body: fields.body.value
        }), "메일 제목과 본문을 저장했습니다.");
    }

    const dialog = document.querySelector("#preview-dialog");
    const previewForm = document.querySelector("#preview-form");
    /** The mail in the dialog: its id and what its boxes held. */
    let shown = null;

    for (const button of document.querySelectorAll("[data-preview]")) {
        const form = button.closest("form");
        button.addEventListener("click", () => run(form, button, async () => {
            const { subject, body, hours } = form.elements;
            const draft = { subject: subject.value, body: body.value, hours: hours?.value || null };
            const mail = await request(`templates/${form.dataset.template}/preview`, { method: "POST", json: draft });
            shown = { id: form.dataset.template, draft };
            const title = form.querySelector("h2").textContent.trim();
            document.querySelector("#preview-title").textContent = `${title}${title.endsWith("메일") ? "" : " 메일"} 미리보기`;
            document.querySelector("#preview-subject").textContent = mail.subject;
            document.querySelector("#preview-body").textContent = mail.text;
            document.querySelector("#preview-errors").hidden = true;
            dialog.showModal();
        }));
    }

    previewForm.addEventListener("submit", event => {
        event.preventDefault();
        run(previewForm, previewForm.querySelector("button[type=submit]"), async () => {
            const to = previewForm.elements.to.value.trim();
            await request(`templates/${shown.id}/test`, { method: "POST", json: { ...shown.draft, to } });
            dialog.close();
            window.adminNotice.show(`테스트 메일을 ${to}(으)로 보냈습니다.`);
        });
    });
})();
