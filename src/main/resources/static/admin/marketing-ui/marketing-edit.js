"use strict";

// A new site mailing (admin/marketing-edit.html): marketing or a notice (공지: notification or message only, no footer, a
// last day), the note on the sender only for messages, the level or group only for those audiences; the web editor
// (site-ui/editor.js) fills contentDoc on submit, then this sends the form as JSON.
(() => {
    const form = document.querySelector("#marketing-form");
    const request = window.adminApi.client(form.dataset.api);
    const errors = document.querySelector("#marketing-errors");
    const submit = document.querySelector("#marketing-submit");
    const labels = {
        kind: "종류", channel: "보낼 방법", audience: "받을 사람", minLevel: "레벨", groupId: "회원 그룹",
        title: "제목", contentDoc: "본문", content: "본문", sendAt: "보낼 시각", expiresOn: "유효기간"
    };
    const exampleTitle = { MARKETING: "", NOTICE: "예: [공지] 1월 5일 서버 점검 안내" };

    function show() {
        const notice = form.elements.kind.value === "NOTICE";
        for (const choice of form.querySelectorAll(".marketing-channel")) {
            choice.hidden = notice && choice.dataset.notice !== "true";
            const radio = choice.querySelector("input");
            if (choice.hidden && radio.checked) {
                radio.checked = false;
            }
        }
        document.querySelector("#notice-hint").hidden = !notice;
        document.querySelector("#marketing-hint").hidden = notice;
        document.querySelector("#footer-note").hidden = notice;
        document.querySelector("#expires-field").hidden = !notice;
        document.querySelector("#title-hint").textContent = notice ? exampleTitle.NOTICE : "광고라면 제목에 직접 \"(광고)\"를 붙이세요.";
        document.querySelector("#sender-field").hidden = form.elements.channel.value !== "MESSAGE";
        document.querySelector("#level-field").hidden = form.elements.audience.value !== "LEVEL";
        document.querySelector("#group-field").hidden = form.elements.audience.value !== "GROUP";
    }

    for (const radio of [...form.elements.kind, ...form.elements.channel, ...form.elements.audience]) {
        radio.addEventListener("change", show);
    }
    show();

    form.addEventListener("submit", async event => {
        event.preventDefault();
        submit.disabled = true;
        const audience = form.elements.audience.value;
        const kind = form.elements.kind.value || "MARKETING";
        try {
            await request("", {
                method: "POST",
                json: {
                    kind,
                    channel: form.elements.channel.value || null, audience: audience || null,
                    minLevel: audience === "LEVEL" && form.elements.minLevel.value ? Number(form.elements.minLevel.value) : null,
                    groupId: audience === "GROUP" && form.elements.groupId.value ? Number(form.elements.groupId.value) : null,
                    title: form.elements.title.value,
                    contentDoc: form.elements.contentDoc?.value ?? null,
                    sendAt: form.elements.sendAt.value || null,
                    expiresOn: kind === "NOTICE" ? form.elements.expiresOn.value || null : null
                }
            });
            window.adminNotice.goWith(form.dataset.list, `'${form.elements.title.value.trim()}' 발송을 예약했습니다.`);
        } catch (error) {
            window.adminApi.showErrors(errors, error, labels);
            errors.scrollIntoView({ block: "center" });
            submit.disabled = false;
        }
    });
})();
