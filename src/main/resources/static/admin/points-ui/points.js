"use strict";

// Giving one member points or taking them (admin/points.html, #grant-dialog); taking is sent as a negative number. Before
// saving it says what the member has now and will have. On a history opened by a member's id, and for "되돌리기" of a row,
// the page knows the nickname only masked: it is the field's hint, and left empty the id is sent.
(() => {
    const request = window.adminApi.client("../api/admin/points");
    const MOST = 1_000_000;
    const dialog = document.querySelector("#grant-dialog");
    const form = document.querySelector("#grant-form");
    const fields = form.elements;
    const errors = document.querySelector("#grant-errors");
    const submit = document.querySelector("#grant-submit");
    const line = document.querySelector("#grant-balance");
    const part = name => line.querySelector(`[data-${name}]`);
    const labels = { nickname: "닉네임", points: "포인트", reason: "사유" };
    const number = value => value.toLocaleString("ko-KR");
    let hinted = null; // the member of the hint, by id
    let asked = null; // whose balance was asked for last
    let balance = null; // what they have, once known

    const taking = () => fields.side.value === "take";

    /** The number to add, negative when taking; null while it is not a whole number of 1 to MOST. */
    function change() {
        const points = Number(fields.points.value);
        return Number.isInteger(points) && points >= 1 && points <= MOST ? (taking() ? -points : points) : null;
    }

    function show() {
        submit.textContent = taking() ? "빼기" : "주기";
        line.hidden = balance === null;
        if (balance === null) {
            return;
        }
        const added = change();
        const after = balance + (added ?? 0);
        part("now").textContent = number(balance);
        part("after").textContent = `${number(after)}점`;
        part("arrow").hidden = added === null;
        part("short").hidden = added === null || !taking() || after >= 0;
    }

    /** Asks what the member has when another one was put in (name-box.js keeps the nickname in the field). */
    async function look() {
        const nickname = fields.nickname.value.trim();
        const who = nickname ? new URLSearchParams({ nickname }) : hinted ? new URLSearchParams({ memberId: hinted }) : null;
        const key = who?.toString() ?? null;
        if (key === asked) {
            return;
        }
        asked = key;
        balance = null;
        show();
        if (key) {
            const found = await request(`grants/balance?${key}`).catch(() => null); // None: the nickname's box says why.
            if (asked === key) {
                balance = found?.balance ?? null;
                show();
            }
        }
    }

    function open({ nickname = "", memberId = null, shown = "", points = null, reason = "" }) {
        form.reset();
        fields.nickname.value = nickname;
        fields.nickname.placeholder = shown;
        hinted = memberId;
        asked = null;
        balance = null;
        if (points !== null) {
            fields.side.value = points < 0 ? "take" : "give";
            fields.points.value = Math.abs(points);
        }
        fields.reason.value = reason;
        errors.hidden = true;
        show();
        look();
        window.adminDialogs.open(dialog);
    }

    form.addEventListener("input", show);
    form.addEventListener("change", show);
    // Leaving the nickname's box puts it in, × takes it out.
    form.addEventListener("focusout", event => {
        if (event.target === fields.nickname) {
            look();
        }
    });
    form.addEventListener("click", event => {
        if (event.target.closest("[data-remove]")) {
            look();
        }
    });

    document.querySelector("#open-grant").addEventListener("click", () => {
        const { member, memberId, shown } = dialog.dataset;
        open({ nickname: member, memberId, shown });
    });

    for (const button of document.querySelectorAll(".undo-grant")) {
        button.addEventListener("click", () => {
            const { memberId, shown, points } = button.dataset;
            open({ memberId, shown, points: -Number(points), reason: `잘못 ${Number(points) > 0 ? "준" : "뺀"} 포인트 되돌리기` });
        });
    }

    window.adminApi.saveForm(form, {
        button: submit,
        errors,
        labels,
        send: () => {
            const points = change();
            if (points === null) {
                const message = `포인트는 1~${number(MOST)} 사이의 숫자로 적어 주세요.`;
                throw { status: 400, message, fields: { points: message } };
            }
            return request("grants", {
                method: "POST",
                json: {
                    nickname: fields.nickname.value.trim(),
                    memberId: hinted ? Number(hinted) : null,
                    points,
                    reason: fields.reason.value
                }
            });
        },
        done: result => `${result.nickname}: ${number(Math.abs(result.points))}점을 ${result.points > 0 ? "주었습니다" : "뺐습니다"}. (보유 ${number(result.balance)}점)`
    });
})();
