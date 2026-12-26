"use strict";

// 차단 / 차단 해제 on the member list (admin/members.html). Blocking asks for a reason and for how long, with nothing
// chosen beforehand; lifting a block only asks to confirm. The days count from the server's today (data-today).
(() => {
    const request = window.adminApi.client("../api/admin/members");
    const dialog = document.querySelector("#block-dialog");
    const form = document.querySelector("#block-form");
    const fields = form.elements;
    const errors = document.querySelector("#block-errors");
    const submit = document.querySelector("#block-submit");
    const who = document.querySelector("#block-who");
    const day = document.querySelector("#block-day");
    const ends = document.querySelector("#block-ends");
    let target = null;

    // The last blocked day of the chosen period (yyyy-MM-dd): null while none is chosen, "" for no end.
    function lastDay() {
        const period = fields.period.value;
        if (period === "" || (period === "day" && !fields.expiresOn.value)) {
            return null;
        }
        if (period === "none") {
            return "";
        }
        if (period === "day") {
            return fields.expiresOn.value;
        }
        const date = new Date(`${form.dataset.today}T00:00:00Z`);
        date.setUTCDate(date.getUTCDate() + Number(period));
        return date.toISOString().slice(0, 10);
    }

    function showEnd() {
        day.hidden = fields.period.value !== "day";
        const last = lastDay();
        ends.hidden = last === null;
        if (last === "") {
            ends.textContent = "차단을 풀 때까지 계속됩니다.";
        } else if (last) {
            const [year, month, date] = last.split("-").map(Number);
            const shown = year === Number(form.dataset.today.slice(0, 4)) ? "" : `${year}년 `;
            ends.textContent = `${shown}${month}월 ${date}일이 끝나면 저절로 풀립니다.`;
        }
    }

    form.addEventListener("change", showEnd);
    fields.expiresOn.addEventListener("input", showEnd);

    for (const button of document.querySelectorAll(".toggle-status")) {
        button.addEventListener("click", async () => {
            if (button.disabled) {
                return;
            }
            const username = button.dataset.username;
            if (button.dataset.next === "BLOCKED") {
                target = button.dataset;
                window.memberInfo.who(who, button.closest("tr"));
                form.reset();
                errors.hidden = true;
                showEnd();
                window.adminDialogs.open(dialog);
                return;
            }
            if (!await window.askBox(button, `회원 '${username}'을(를) 차단 해제할까요?`)) {
                return;
            }
            button.disabled = true;
            try {
                await request(`${encodeURIComponent(button.dataset.id)}/status`, { method: "PATCH", json: { status: "ACTIVE" } });
                window.adminNotice.reloadWith(`회원 '${username}'을(를) 차단 해제했습니다.`);
            } catch (error) {
                button.disabled = false;
                window.alert(error.status ? error.message : window.adminApi.connectionError);
            }
        });
    }

    window.adminApi.saveForm(form, {
        button: submit,
        errors,
        labels: { reason: "이유", expiresOn: "기간" },
        send: () => {
            const last = lastDay();
            return request(`${encodeURIComponent(target.id)}/status`, {
                method: "PATCH",
                json: { status: "BLOCKED", reason: fields.reason.value, expiresOn: last || null, noEnd: last === "" }
            });
        },
        done: () => `회원 '${target.username}'을(를) 차단했습니다.`
    });
})();
