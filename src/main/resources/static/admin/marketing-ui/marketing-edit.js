"use strict";

// A new site mailing (admin/marketing-edit.html): a notice (공지: notification or message only, no footer, a last day) or
// marketing, the note on the sender only for messages, the level or group only for those audiences, a day and a time only
// for "날짜와 시각 정하기". The line above the buttons says when it goes and to how many members, and "지금 바로" asks once
// more. The web editor (site-ui/editor.js) fills contentDoc on submit, then this sends the form as JSON.
(() => {
    const form = document.querySelector("#marketing-form");
    const fields = form.elements;
    const request = window.adminApi.client(form.dataset.api);
    const period = window.adminPeriod;
    const now = period.clock(form);
    const errors = document.querySelector("#marketing-errors");
    const says = document.querySelector("#marketing-says");
    const submit = document.querySelector("#marketing-submit");
    const labels = {
        kind: "종류", channel: "보낼 방법", audience: "받을 사람", minLevel: "레벨", groupId: "회원 그룹",
        title: "제목", contentDoc: "본문", content: "본문", sendAt: "보낼 때", sendDay: "보낼 날짜", sendTime: "보낼 시각",
        expiresOn: "유효기간"
    };
    let members = null; // how many it goes to, null until the server has told
    let asked = null; // the choices they were counted for

    const isNotice = () => fields.kind.value === "NOTICE";
    const isNow = () => fields.when.value === "NOW";
    const sendAt = () => isNow() || !fields.sendDay.value || !fields.sendTime.value ? null
        : `${fields.sendDay.value}T${fields.sendTime.value}`;

    function show() {
        const notice = isNotice();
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
        document.querySelector("#title-hint").textContent = notice ? "예: [공지] 1월 5일 서버 점검 안내"
            : "광고라면 제목에 직접 \"(광고)\"를 붙이세요.";
        document.querySelector("#sender-field").hidden = fields.channel.value !== "MESSAGE";
        document.querySelector("#level-field").hidden = fields.audience.value !== "LEVEL";
        document.querySelector("#group-field").hidden = fields.audience.value !== "GROUP";
        document.querySelector("#send-at").hidden = isNow();
        submit.textContent = isNow() ? "지금 보내기" : "발송 예약";
        count();
        say();
    }

    function audience() {
        const chosen = fields.audience.value;
        return {
            kind: fields.kind.value, channel: fields.channel.value || null, audience: chosen || null,
            minLevel: chosen === "LEVEL" && fields.minLevel.value ? Number(fields.minLevel.value) : null,
            groupId: chosen === "GROUP" && fields.groupId.value ? Number(fields.groupId.value) : null
        };
    }

    async function count() {
        const chosen = Object.entries(audience()).filter(([, value]) => value !== null);
        const query = new URLSearchParams(chosen).toString();
        if (query === asked) {
            return;
        }
        asked = query;
        members = null;
        const answer = fields.channel.value ? await request(`recipients?${query}`).catch(() => null) : null;
        if (query === asked) {
            members = answer?.members ?? null;
            say();
        }
    }

    // "공지 쪽지" and the particle that follows it, which depends on whether its last letter ends in a consonant.
    function what(afterConsonant, afterVowel) {
        const way = form.querySelector("input[name=channel]:checked").closest("label").textContent.trim();
        const last = way.charCodeAt(way.length - 1) - 0xAC00;
        return `${isNotice() ? "공지" : "마케팅"} ${way}${last >= 0 && last % 28 ? afterConsonant : afterVowel}`;
    }

    const whom = () => members === null ? isNotice() ? "받을 회원 모두" : "수신에 동의한 회원"
        : `회원 ${members.toLocaleString("ko-KR")}명`;

    function problems() {
        const found = {};
        for (const name of isNow() ? ["expiresOn"] : ["sendDay", "sendTime", "expiresOn"]) {
            const problem = name === "expiresOn" && !isNotice() ? null : period.halfFilled(fields[name]);
            if (problem) {
                found[name] = problem;
            }
        }
        if (!isNow()) {
            if (!fields.sendDay.value) {
                found.sendDay ??= "보낼 날짜를 골라 주세요.";
            }
            if (!fields.sendTime.value) {
                found.sendTime ??= "보낼 시각을 정해 주세요.";
            }
            if (!Object.keys(found).length && sendAt() < now()) {
                found.sendDay = "이미 지난 때입니다. 지금 보내려면 \"지금 바로\"를 고르세요.";
            }
        }
        return found;
    }

    function say() {
        const [problem] = Object.values(problems());
        period.write(says, !fields.channel.value ? ["보낼 방법을 골라 주세요."]
            : problem ? [{ warning: problem }]
            : members === 0 ? [{ warning: "지금은 받을 회원이 없습니다. 받을 사람을 확인해 주세요." }]
            : isNow() ? [{ strong: "지금 바로" }, ` ${what("이", "가")} `, { strong: whom() }, "에게 갑니다."]
            : [{ strong: period.words.at(sendAt(), now()) }, `에 ${what("이", "가")} `, { strong: whom() },
                "에게 갑니다. 그 전까지는 취소할 수 있습니다."]);
    }

    form.addEventListener("change", show);
    // Nothing is said of a year still being typed digit by digit.
    document.querySelector("#send-at").addEventListener("input", event => !event.target.validity.rangeUnderflow && say());
    form.addEventListener("focusout", say);
    show();

    const send = window.adminFormCheck.start(form, problems);
    form.addEventListener("submit", async event => {
        event.preventDefault();
        submit.disabled = true;
        const title = fields.title.value.trim();
        try {
            const sent = await send(async () => {
                if (isNow() && fields.channel.value
                    && !await window.askBox(submit, `${what("을", "를")} ${whom()}에게 지금 보냅니다. 보낼까요?`)) {
                    return false;
                }
                await request("", {
                    method: "POST",
                    json: {
                        ...audience(), title: fields.title.value, contentDoc: fields.contentDoc?.value ?? null,
                        sendAt: sendAt(), expiresOn: isNotice() ? fields.expiresOn.value || null : null
                    }
                });
                return true;
            });
            if (sent) {
                window.adminNotice.goWith(form.dataset.list, isNow() ? `'${title}' 발송을 시작합니다. 1분 안에 나갑니다.`
                    : `'${title}' 발송을 예약했습니다.`);
                return;
            }
        } catch (error) {
            window.adminApi.showErrors(errors, error, labels);
            errors.scrollIntoView({ block: "center" });
        }
        submit.disabled = false;
    });
})();
