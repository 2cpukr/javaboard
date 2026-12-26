"use strict";

// The account part of the member edit dialog (admin/members.html): on opening it shows whether the member's email is
// verified, their SNS links with "해제" (DELETE /api/admin/members/{id}/social/{provider}, at once) and points
// "로그인 기록 보기" at the security log of that member; on saving it sends the verified box when it was changed
// (PUT /api/admin/members/{id}/email-verified). members.js calls load and save.
window.memberAccount = (() => {
    const request = window.adminApi.client("../api/admin/members");
    const verifiedBox = document.querySelector("#info-email-verified");
    const verifiedAt = document.querySelector("#info-email-verified-at");
    const socialBox = document.querySelector("#info-social");
    const socialList = document.querySelector("#info-social-list");
    const signIns = document.querySelector("#info-sign-ins");
    const errors = document.querySelector("#info-errors");
    const fields = verifiedBox.closest("form").elements;
    let loaded = null;

    function socialRow(memberId, link) {
        const row = document.createElement("li");
        row.className = "flex items-center justify-between gap-2 px-3 py-2";
        const text = document.createElement("span");
        const name = document.createElement("span");
        name.className = "font-medium";
        name.textContent = link.label;
        text.append(name);
        const detail = document.createElement("span");
        detail.className = "text-xs text-slate-500";
        detail.textContent = link.linked
            ? ` ${[link.email, link.connectedAt ? `${link.connectedAt.substring(0, 10)} 연결` : null].filter(Boolean).join(" · ")}`
            : " 연결 안 됨";
        text.append(detail);
        row.append(text);
        if (link.linked) {
            const button = document.createElement("button");
            button.type = "button";
            button.className = "social-unlink inline-flex items-center rounded-md border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500";
            button.dataset.provider = link.provider;
            button.textContent = "해제";
            button.addEventListener("click", () => unlink(memberId, link, button));
            row.append(button);
        }
        return row;
    }

    // Without an email there is nothing to verify.
    const showVerified = () => { verifiedBox.hidden = !loaded || !fields.email.value.trim(); };
    fields.email.addEventListener("input", showVerified);

    function show(memberId, account) {
        fields.emailVerified.checked = account.emailVerified;
        verifiedAt.textContent = account.emailVerifiedAt ? `(${account.emailVerifiedAt} 인증)` : "";
        showVerified();
        socialList.replaceChildren(...account.links.map(link => socialRow(memberId, link)));
        socialBox.hidden = account.links.length === 0;
    }

    async function unlink(memberId, link, button) {
        if (!await window.askBox(button, `${link.label} 연동을 해제할까요? 바로 저장됩니다.`)) {
            return;
        }
        button.disabled = true;
        try {
            const account = await request(`${encodeURIComponent(memberId)}/social/${encodeURIComponent(link.provider)}`,
                { method: "DELETE" });
            loaded = { id: memberId, account };
            show(memberId, account);
            errors.hidden = true;
        } catch (error) {
            window.adminApi.showErrors(errors, error, {});
            button.disabled = false;
        }
    }

    async function load(memberId) {
        loaded = null;
        verifiedBox.hidden = true;
        socialBox.hidden = true;
        if (signIns) {
            signIns.href = signIns.dataset.base + encodeURIComponent(memberId);
        }
        try {
            const account = await request(`${encodeURIComponent(memberId)}/account`);
            loaded = { id: memberId, account };
            show(memberId, account);
        } catch {
            // Without it the dialog still edits the member; nothing here is sent.
        }
    }

    // Sends the verified box only when the administrator changed it.
    async function save(memberId) {
        if (!loaded || loaded.id !== memberId || !fields.email.value.trim()
            || fields.emailVerified.checked === loaded.account.emailVerified) {
            return;
        }
        await request(`${encodeURIComponent(memberId)}/email-verified`,
            { method: "PUT", json: { verified: fields.emailVerified.checked } });
    }

    return { load, save };
})();
