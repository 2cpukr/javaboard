"use strict";

// 메일 설정: the services and servers the mails go through (PUT server), a test mail (POST test, waits for the server), email verification with
// its template (PUT verification) and the members' other mails (PUT templates/{id}). Each form sends its fields as
// JSON, saved with the bar of the screen (common-ui/setting-forms.js). "미리보기" shows a mail as its boxes stand, saved or not (POST
// templates/{id}/preview), and sends that same mail as a test from the dialog (POST templates/{id}/test).
(() => {
    const request = window.adminApi.client("../api/admin/mail");
    const labels = {
        to: "받을 주소", hours: "링크를 쓸 수 있는 시간", subject: "제목", body: "본문"
    };

    /** Runs what a form's button does, with the button off meanwhile and errors shown inside the form, or right below the mail. */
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
        window.adminSettingForms.add(form, {
            send: () => request(path, { method: "PUT", json: values(form.elements) }),
            done
        });
    }

    const serverForm = document.querySelector("#server-form");

    /** Shows the services and the server that are chosen, and offers the first one not as its own stand-in. */
    function drawChosen() {
        const { first, second } = serverForm.elements;
        for (const option of second.options) {
            option.hidden = option.disabled = option.value === first.value;
        }
        if (second.value === first.value || second.selectedIndex < 0) {
            second.value = "none";
        }
        const chosen = [first.value, second.value];
        const rows = [...document.querySelectorAll("[data-service]")];
        rows.forEach(row => { row.hidden = !chosen.includes(row.dataset.service); });
        document.querySelector("#mail-services").hidden = rows.every(row => row.hidden);
        document.querySelector("#mail-stand-in").hidden = second.value === "none";
        document.querySelector("#mail-other").hidden = !chosen.includes("smtp");
    }

    serverForm.addEventListener("input", drawChosen);
    window.addEventListener("pageshow", drawChosen);
    drawChosen();

    settings(serverForm, "server", fields => ({
        first: fields.first.value, second: fields.second.value,
        resendDaily: fields.resendDaily.value || 0, brevoDaily: fields.brevoDaily.value || 0,
        host: fields.host.value, port: fields.port.value || 0, username: fields.username.value,
        security: fields.security.value, from: fields.from.value, siteUrl: fields.siteUrl.value
    }), "메일 설정을 저장했습니다.");

    const testForm = document.querySelector("#test-form");
    testForm.addEventListener("submit", event => {
        event.preventDefault();
        run(testForm, testForm.querySelector("button[type=submit]"), async () => {
            const to = testForm.elements.to.value;
            await request("test", { method: "POST", json: { to, service: testForm.elements.service?.value ?? null } });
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
            document.querySelector("#preview-title").textContent = `${form.dataset.label} 미리보기`;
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
