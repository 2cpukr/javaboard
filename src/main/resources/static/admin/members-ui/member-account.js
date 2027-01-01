"use strict";

// The account part of the member edit dialog (admin/members.html): on opening it shows whether the member's email is
// verified, their SNS links with "해제" (DELETE /api/admin/members/{id}/social/{provider}, at once; for a member's
// only way to sign in it says so before asking), the day a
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

    /** No password, and no other link that still works: unlinked, the member cannot sign in. */
    const onlySignIn = (link, { hasPassword, links, disconnected }) => !hasPassword
        && !links.some(other => other.linked && other.provider !== link.provider && !disconnected?.[other.provider]);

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

    function question(link, account) {
        const asked = `${link.label} 연동을 해제할까요? 바로 저장됩니다.`;
        if (!onlySignIn(link, account)) {
            return [asked];
        }
        const back = account.canResetPassword
            ? "다시 들어오려면 등록된 이메일로 비밀번호 찾기를 해야 하니, 회원이 지금 쓰는 이메일인지 먼저 확인하세요."
            : "비밀번호 찾기도 할 수 없는 회원이라, 새 비밀번호를 저장해 알려 주어야 다시 들어올 수 있습니다.";
        return [asked, { note: `비밀번호가 없어 이 회원은 로그인할 방법이 없어집니다. ${back}` }];
    }

    async function unlink(memberId, link, button) {
        if (!await window.askBox(button, ...question(link, loaded.account))) {
            return;
        }
        button.disabled = true;
        try {
            const { links, disconnected } = await request(
                `${encodeURIComponent(memberId)}/social/${encodeURIComponent(link.provider)}`, { method: "DELETE" });
            Object.assign(loaded.account, { links, disconnected }); // The verified box stays as it was ticked.
            showLinks(memberId, loaded.account);
            errors.hidden = true;
        } catch (error) {
            window.adminApi.showErrors(errors, error, {});
            button.disabled = false;
        }
    }

    // Sends the verified box when it is not what the server has. changed: a new email or password was just saved, and with
    // the email the server took the verified mark away, so what it has is read again first.
    async function save(memberId, changed) {
        if (!loaded || loaded.id !== memberId) {
            return;
        }
        if (changed) {
            loaded.account = await request(`${encodeURIComponent(memberId)}/account`);
            showLinks(memberId, loaded.account);
        }
        if (!fields.email.value.trim() || fields.emailVerified.checked === loaded.account.emailVerified) {
            return;
        }
        show(memberId, await request(`${encodeURIComponent(memberId)}/email-verified`,
            { method: "PUT", json: { verified: fields.emailVerified.checked } }));
    }

    return { read, show, save };
})();
