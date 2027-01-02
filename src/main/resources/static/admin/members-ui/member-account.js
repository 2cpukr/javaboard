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

    /** With a link that still works they get in by themselves, and the rows of other SNSs stay quiet. */
    const canSignIn = ({ links, disconnected }) => links.some(other => other.linked && !disconnected?.[other.provider]);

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
        const { socialMail } = loaded.account;
        if (socialMail.provider === link.provider) {
            text.append(sentMail(memberId, socialMail));
        }
        const mails = link.available && !socialMail.problem;
        if (link.linked) {
            const button = rowButton("social-unlink", link, "해제");
            button.addEventListener("click", () => (mails ? choose(memberId, link, button) : unlink(memberId, link, button)));
            row.append(button);
        } else if (mails && !canSignIn(loaded.account)) {
            row.append(mailButton(memberId, link));
        }
        return row;
    }

    function rowButton(name, link, label) {
        const button = document.createElement("button");
        button.type = "button";
        button.className = `${name} admin-row-button shrink-0 whitespace-nowrap`;
        button.dataset.provider = link.provider;
        button.textContent = label;
        return button;
    }

    function mailButton(memberId, link) {
        const button = rowButton("social-mail", link, "연결 메일 보내기");
        button.addEventListener("click", () => mail(memberId, link, button));
        return button;
    }

    /** Where the mail went whose link still works, and the button that takes it back. */
    function sentMail(memberId, { email, until }) {
        const sent = document.createElement("span");
        sent.className = "social-mail-sent block text-xs text-indigo-700";
        sent.textContent = `${email}에 연결 메일 보냄, ${until}까지 `;
        const button = document.createElement("button");
        button.type = "button";
        button.className = "social-mail-cancel font-medium underline";
        button.textContent = "취소";
        button.setAttribute("aria-label", "연결 메일 취소");
        button.addEventListener("click", () => change(button, memberId, "social-mail", { method: "DELETE" }));
        sent.append(button);
        return sent;
    }

    /** "해제" ends nothing yet: the two things it may mean take its place, until Escape or a press elsewhere. */
    function choose(memberId, link, button) {
        const remove = rowButton("social-delete", link, "연결 삭제");
        remove.addEventListener("click", () => unlink(memberId, link, remove));
        const both = document.createElement("span");
        both.className = "social-choice flex shrink-0 gap-1.5";
        both.append(mailButton(memberId, link), remove);
        const back = () => {
            document.removeEventListener("pointerdown", elsewhere);
            if (both.isConnected) {
                both.replaceWith(button);
            }
        };
        // A question in front of the dialog (askBox) is not elsewhere.
        const elsewhere = event => {
            if (!both.contains(event.target) && !event.target.closest(".ask-box")) {
                back();
            }
        };
        document.addEventListener("pointerdown", elsewhere);
        both.addEventListener("keydown", event => {
            if (event.key === "Escape") {
                event.preventDefault();
                event.stopPropagation();
                back();
                button.focus();
            }
        });
        button.replaceWith(both);
        both.firstElementChild.focus();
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
        if (await window.askBox(button, ...question(link, loaded.account))) {
            await change(button, memberId, `social/${encodeURIComponent(link.provider)}`, { method: "DELETE" });
        }
    }

    /** Asks for the member's address and mails the link that connects this SNS. */
    async function mail(memberId, link, button) {
        const form = document.createElement("form");
        const email = document.createElement("input");
        Object.assign(email, { type: "email", name: "email", required: true, maxLength: 255, autocomplete: "off",
            className: "ask-box-select", placeholder: "회원이 지금 쓰는 이메일" });
        email.setAttribute("aria-label", "회원이 지금 쓰는 이메일");
        form.append(email);
        const asked = await window.askBox(button, `${link.label} 연결 메일을 어디로 보낼까요?`, {
            note: "메일의 링크를 여는 사람이 이 계정의 주인이 됩니다. 정말 그 회원인지 먼저 확인하세요.",
            fields: form, answers: [{ label: "취소", answer: false }, { label: "보내기", answer: true }] });
        if (asked) {
            await change(button, memberId, `social/${encodeURIComponent(link.provider)}/mail`,
                { method: "POST", json: { email: email.value } });
        }
    }

    /** Sends a change of the SNS rows and shows them as they are afterwards; the verified box stays as it was ticked. */
    async function change(button, memberId, path, options) {
        button.disabled = true;
        try {
            const { links, disconnected, socialMail } = await request(`${encodeURIComponent(memberId)}/${path}`, options);
            Object.assign(loaded.account, { links, disconnected, socialMail });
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
