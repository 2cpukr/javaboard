"use strict";

// 메일 설정: the SMTP server (PUT server), a test mail (POST test, waits for the server), email verification with
// its template (PUT verification) and the other members' mail subjects (PUT subjects). Each form sends its fields as JSON and shows errors inside itself.
(() => {
    const request = window.adminApi.client("../api/admin/mail");
    const labels = {
        host: "서버 주소", port: "포트", username: "아이디", security: "연결 보안", from: "보내는 주소", siteUrl: "사이트 주소",
        to: "받을 주소", enabled: "가입 이메일 인증", hours: "링크 유효 시간", dailyLimit: "하루 발송 한도",
        subject: "메일 제목", body: "메일 본문", reauth: "본인 확인 코드 메일 제목", findUsername: "아이디 찾기 메일 제목",
        passwordReset: "비밀번호 재설정 메일 제목"
    };

    function wire(selector, path, method, values, done) {
        const form = document.querySelector(selector);
        const errors = form.querySelector("[role=alert]");
        const button = form.querySelector("button[type=submit]");
        form.addEventListener("submit", async event => {
            event.preventDefault();
            button.disabled = true;
            errors.replaceChildren();
            errors.hidden = true;
            try {
                await request(path, { method, json: values(form.elements) });
                done(form);
            } catch (error) {
                window.adminApi.showErrors(errors, error, labels);
            } finally {
                button.disabled = false;
            }
        });
    }

    wire("#server-form", "server", "PUT", fields => ({
        host: fields.host.value, port: fields.port.value || 0, username: fields.username.value,
        security: fields.security.value, from: fields.from.value, siteUrl: fields.siteUrl.value
    }), () => window.adminNotice.reloadWith("메일 서버 설정을 저장했습니다."));

    wire("#test-form", "test", "POST", fields => ({ to: fields.to.value }),
        form => window.adminNotice.show(`테스트 메일을 ${form.elements.to.value.trim()}(으)로 보냈습니다.`));

    wire("#verification-form", "verification", "PUT", fields => ({
        enabled: fields.enabled.checked, hours: fields.hours.value, dailyLimit: fields.dailyLimit.value,
        subject: fields.subject.value, body: fields.body.value
    }), () => window.adminNotice.reloadWith("가입 이메일 인증 설정을 저장했습니다."));

    wire("#subjects-form", "subjects", "PUT", fields => ({
        reauth: fields.reauth.value, findUsername: fields.findUsername.value, passwordReset: fields.passwordReset.value
    }), () => window.adminNotice.reloadWith("메일 제목을 저장했습니다."));
})();
