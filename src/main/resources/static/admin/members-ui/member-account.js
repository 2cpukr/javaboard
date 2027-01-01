"use strict";

// The account part of the member edit dialog (admin/members.html): on opening it shows whether the member's email is
// verified, their SNS links with "해제" (DELETE /api/admin/members/{id}/social/{provider}, at once), the day a
// member ended one at the SNS itself, and points
// "로그인 기록 보기" at the security log of that member; on saving it sends the verified box when it was changed
// (PUT /api/admin/members/{id}/email-verified). members.js calls read, show and save.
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

    function socialRow(memberId, link, disconnected) {
        const row = document.createElement("li");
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
        if (link.linked && disconnected) {
            const ended = document.createElement("span");
            ended.className = "social-ended block text-xs text-amber-700";
            ended.textContent = `${disconnected} ${link.label}에서 연결 끊음`;
            text.append(ended);
        }
        row.append(text);
        if (link.linked) {
            const button = document.createElement("button");
            button.type = "button";
            button.className = "social-unlink admin-row-button";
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

    /** The member's account part; null when it did not come: the dialog still edits the member, and nothing here is sent. */
    const read = memberId => request(`${encodeURIComponent(memberId)}/account`).catch(() => null);

    function show(memberId, account) {
        if (signIns) {
            signIns.href = signIns.dataset.base + encodeURIComponent(memberId);
        }
        loaded = account && { id: memberId, account };
        socialBox.hidden = verifiedBox.hidden = true;
        if (!account) {
            return;
        }
        fields.emailVerified.checked = account.emailVerified;
        verifiedAt.textContent = account.emailVerifiedAt ? `(${account.emailVerifiedAt} 인증)` : "";
        showVerified();
        showLinks(memberId, account);
    }

    function showLinks(memberId, account) {
        socialList.replaceChildren(...account.links.map(link => socialRow(memberId, link, (account.disconnected || {})[link.provider])));
        socialBox.hidden = account.links.length === 0;
    }

    async function unlink(memberId, link, button) {
        if (!await window.askBox(button, `${link.label} 연동을 해제할까요? 바로 저장됩니다.`)) {
            return;
        }
        button.disabled = true;
        try {
            showLinks(memberId, await request(`${encodeURIComponent(memberId)}/social/${encodeURIComponent(link.provider)}`,
                { method: "DELETE" })); // The verified box stays as it was ticked.
            errors.hidden = true;
        } catch (error) {
            window.adminApi.showErrors(errors, error, {});
            button.disabled = false;
        }
    }

    // Sends the verified box only when the administrator changed it.
    async function save(memberId) {
        if (!loaded || loaded.id !== memberId || !fields.email.value.trim()
            || fields.emailVerified.checked === loaded.account.emailVerified) {
            return;
        }
        show(memberId, await request(`${encodeURIComponent(memberId)}/email-verified`,
            { method: "PUT", json: { verified: fields.emailVerified.checked } }));
    }

    return { read, show, save };
})();
