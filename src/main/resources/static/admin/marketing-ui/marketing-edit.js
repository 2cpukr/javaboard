"use strict";

// A new marketing mailing (admin/marketing-edit.html): the sender field only for messages, the level or group only for
// those audiences; the web editor (site-ui/editor.js) fills contentDoc on submit, then this sends the form as JSON.
(() => {
    const form = document.querySelector("#marketing-form");
    const request = window.adminApi.client(form.dataset.api);
    const errors = document.querySelector("#marketing-errors");
    const submit = document.querySelector("#marketing-submit");
    const labels = {
        channel: "보낼 방법", audience: "받을 사람", minLevel: "레벨", groupId: "회원 그룹",
        senderNickname: "보내는 회원 닉네임", title: "제목", contentDoc: "본문", content: "본문", sendAt: "보낼 시각"
    };

    function show() {
        document.querySelector("#sender-field").hidden = form.elements.channel.value !== "MESSAGE";
        document.querySelector("#level-field").hidden = form.elements.audience.value !== "LEVEL";
        document.querySelector("#group-field").hidden = form.elements.audience.value !== "GROUP";
    }

    for (const radio of [...form.elements.channel, ...form.elements.audience]) {
        radio.addEventListener("change", show);
    }
    show();

    form.addEventListener("submit", async event => {
        event.preventDefault();
        submit.disabled = true;
        const audience = form.elements.audience.value;
        try {
            await request("", {
                method: "POST",
                json: {
                    channel: form.elements.channel.value || null, audience: audience || null,
                    minLevel: audience === "LEVEL" && form.elements.minLevel.value ? Number(form.elements.minLevel.value) : null,
                    groupId: audience === "GROUP" && form.elements.groupId.value ? Number(form.elements.groupId.value) : null,
                    senderNickname: form.elements.senderNickname.value,
                    title: form.elements.title.value,
                    contentDoc: form.elements.contentDoc?.value ?? null,
                    sendAt: form.elements.sendAt.value || null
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
