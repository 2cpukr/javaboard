"use strict";

// Shared by every site page (fragments/head.html).

/** Runs at once, or once a page drawn ahead of the click is really shown. */
window.javaboardWhenShown = run => {
    if (document.prerendering) {
        document.addEventListener("prerenderingchange", run, {once: true});
    } else {
        run();
    }
};

/**
 * Whether a script may put the cursor in a box: not on a phone or a tablet, where the keyboard would cover the page. A
 * Windows computer with a touch screen may say that nothing hovers over it, though it has a mouse, so it is not asked.
 */
window.javaboardMovesCursor = () => window.matchMedia("(hover: hover)").matches || navigator.userAgent.includes("Windows");

// Forms marked data-confirm (deleting a post, removing messages, blocking a member) ask before they are sent, in a box
// by the pressed button (ask-box.js); a button marked data-no-confirm sends the same form elsewhere without asking
// (keeping the checked messages of a box). Text being written on the page that would go with it is named in the same
// question (unsent-text.js).
// An empty data-confirm sends without asking, until a script fills it in (daily-vote.js).
// The page's own forms, and those of parts that take their place later (swap-parts.js).
window.javaboardAskFirst = part => {
    for (const form of part.querySelectorAll("form[data-confirm]")) {
        askFirst(form);
    }
};
window.javaboardAskFirst(document);

function askFirst(form) {
    let agreed = false;
    form.addEventListener("submit", async event => {
        const pressed = event.submitter;
        if (agreed || !form.dataset.confirm || pressed?.hasAttribute("data-no-confirm")) {
            return;
        }
        event.preventDefault();
        const question = [form.dataset.confirm, window.javaboardUnsentNote?.(form)].filter(Boolean).join(" ");
        if (await window.askBox(pressed ?? form, question)) {
            agreed = true;
            try {
                form.requestSubmit(pressed);
            } finally {
                agreed = false;
            }
        }
    });
}

// The sidebar menu (fragments/sidebar-parts :: menu) starts folded on phones (hidden, lg:block on wide screens); its
// 메뉴 button, hidden until this script runs, opens and closes it. Only the "hidden" class changes, so a menu closed
// on a phone still shows once the window is wide. A site's own folded part works the same way with a button marked
// data-fold-toggle (for example a footer folded on phones): <button data-fold-toggle aria-controls="id"
// aria-expanded="false" hidden> and the part with class "hidden lg:block". With data-fold-src="/address" the part is
// empty in the page and its contents are fetched from that address the first time it is opened (the footer of a
// phone's page, /site-footer), or at once when the button is not shown (a phone browser on a wide screen).
// With data-fold-away the part is a small box over the page, closed again by a press elsewhere, moving on or Escape.
// Where a box to fill in is described by that part (aria-describedby), Tab passes over the button, so it goes from box to box,
// and F1 in the box opens the part.
// window.javaboardFolds(root) starts those of a part that came later (a form's window, form-window.js).
window.javaboardFolds = root => root.querySelectorAll("button[aria-controls][aria-expanded]#board-menu-toggle, button[aria-controls][aria-expanded][data-fold-toggle]").forEach(toggle => {
    const part = document.getElementById(toggle.getAttribute("aria-controls"));
    if (!part) {
        return;
    }
    let loading = null;
    const load = () => {
        if (!toggle.dataset.foldSrc || loading) {
            return;
        }
        loading = fetch(toggle.dataset.foldSrc, { credentials: "same-origin" })
            .then(response => response.ok ? response.text() : Promise.reject(new Error(String(response.status))))
            .then(html => {
                part.innerHTML = html;
            })
            .catch(() => {
                loading = null;
            });
    };
    toggle.hidden = false;
    if (getComputedStyle(toggle).display === "none") {
        load();
    }
    toggle.addEventListener("click", () => {
        const open = toggle.getAttribute("aria-expanded") !== "true";
        toggle.setAttribute("aria-expanded", String(open));
        part.classList.toggle("hidden", !open);
        if (open) {
            load();
        }
    });
    if (toggle.hasAttribute("data-fold-away")) {
        if (document.querySelector(`:is(input, select, textarea)[aria-describedby~="${part.id}"]`)) {
            toggle.tabIndex = -1;
            toggle.title = `${toggle.getAttribute("aria-label")} (F1)`;
        }
        const away = event => {
            if (toggle.getAttribute("aria-expanded") === "true" && !toggle.contains(event.target) && !part.contains(event.target)) {
                toggle.click();
            }
        };
        document.addEventListener("pointerdown", away);
        document.addEventListener("focusin", away);
        document.addEventListener("keydown", event => {
            if (event.key === "Escape" && toggle.getAttribute("aria-expanded") === "true") {
                toggle.click();
            }
        });
    }
});
window.javaboardFolds(document);
document.addEventListener("keydown", event => {
    if (event.key !== "F1" || !event.target.matches?.("input, select, textarea")) {
        return;
    }
    const parts = (event.target.getAttribute("aria-describedby") ?? "").split(" ");
    const toggle = [...document.querySelectorAll("button[data-fold-away]")]
        .find(button => parts.includes(button.getAttribute("aria-controls")) && button.checkVisibility());
    if (toggle) {
        event.preventDefault(); // The browser's own help.
        toggle.click();
    }
});

// Signing out leads home, or leaves the member on a page everyone sees (MemberSignOut), so a toast says it is done, unless
// the button is still there: then the sign-out was refused (a page left open since an earlier sign-in). What was typed on
// their pages and waits for them (stored-forms.js) goes then. And what sign-in.js keeps of a sign-in form lasts only until
// the next page.
const SIGNED_OUT = "javaboard-signed-out";
const signOutForms = document.querySelectorAll('form[action$="/logout"]');
try {
    if (sessionStorage.getItem(SIGNED_OUT)) {
        sessionStorage.removeItem(SIGNED_OUT);
        if (signOutForms.length === 0) {
            sessionStorage.removeItem("javaboard-typed");
            window.addEventListener("DOMContentLoaded", () => window.javaboardToast("로그아웃되었습니다."));
        }
    }
    if (!/\/(login|challenge)$/.test(location.pathname)) {
        sessionStorage.removeItem("javaboard-sign-in");
    }
} catch {
    // Storage refused (private mode): nothing was kept.
}
for (const form of signOutForms) {
    form.addEventListener("submit", () => {
        try {
            sessionStorage.setItem(SIGNED_OUT, "true");
        } catch {
            // The page alone shows it: 로그인 is back.
        }
    });
}

// The new-notifications notice after signing in (fragments/notification :: loginAlert).
document.querySelector("dialog[data-auto-open]")?.showModal();

// Links marked data-popup (the ✉ links, "쪽지" next to a name) open in the one message window. On narrow screens,
// or when the browser blocks popups, the link's own target="_blank" opens it as a tab instead (rel="opener", same
// site, so the tab can still update the badge below). The window opens at the top left of this browser window (not of
// the whole screen), a little inside it.
const MESSAGE_WINDOW = "javaboard-messages";
const MESSAGE_WINDOW_INSET = 40;
// Its size is set once, as it opens, and never changed after: 쪽지 쓰기 fits it without scrolling, a longer list scrolls inside.
const MESSAGE_WINDOW_WIDTH = 760;
const MESSAGE_WINDOW_HEIGHT = 600;
let messageWindow = null;
const narrow = window.matchMedia("(max-width: 640px)");
const openInMessageWindow = (link, event) => {
    if (narrow.matches || event.ctrlKey || event.metaKey || event.shiftKey) {
        return;
    }
    if (!messageWindow || messageWindow.closed) {
        const left = Math.round(window.screenX + MESSAGE_WINDOW_INSET);
        const top = Math.round(window.screenY + MESSAGE_WINDOW_INSET);
        // The height is that of the page inside; the title bar needs room on a low screen.
        const height = Math.min(MESSAGE_WINDOW_HEIGHT, screen.availHeight - 80);
        // Without an address: one opened from the page before this one is found by its name, just as it is.
        messageWindow = window.open("", MESSAGE_WINDOW,
            `width=${MESSAGE_WINDOW_WIDTH},height=${height},left=${left},top=${top},scrollbars=yes,resizable=yes`);
    }
    if (!messageWindow) {
        return;
    }
    event.preventDefault();
    messageWindow.focus();
    // It shows the page asked for, at the size and place the member left it, unless a message is being written there:
    // then the window itself answers (messages.js).
    let writing = false;
    try {
        writing = messageWindow.javaboardWriting?.(link.href) === true;
    } catch {
        // It has moved to another site.
    }
    if (!writing) {
        messageWindow.location.href = link.href;
    }
};
for (const link of document.querySelectorAll("a[data-popup]")) {
    link.addEventListener("click", event => openInMessageWindow(link, event));
}

// Clicking a member's name (fragments/member :: name) opens a small menu under it: whose it is (nickname and level), 쪽지 쓰기, 포인트 선물하기 and 차단하기 or
// 차단 풀기 (in the message window) and 작성글 보기, from its data-member-* links, which name the member only by public id (a withdrawn member's
// name, data-member-gone, says only "탈퇴한 회원입니다"). The comment bot's name, no member's, tells how the bot works instead (data-member-rules). One menu for the
// page, closed by clicking elsewhere, Escape or scrolling. The name sits in a list row's link, so a click on it never
// follows that link.
(() => {
    let menu = null;
    let owner = null;
    const close = () => {
        menu?.remove();
        owner?.setAttribute("aria-expanded", "false");
        menu = null;
        owner = null;
    };
    const item = (text, href, popup) => {
        const link = document.createElement("a");
        link.href = href;
        link.textContent = text;
        link.setAttribute("role", "menuitem");
        link.className = "member-menu-item block whitespace-nowrap px-4 py-2 text-sm text-slate-700 hover:bg-slate-100";
        if (popup) {
            link.target = "_blank";
            link.rel = "opener";
            link.addEventListener("click", event => {
                openInMessageWindow(link, event);
                close();
            });
        }
        return link;
    };
    // Whose menu it is: a name may be shown as an icon only. The menu's own name says it to screen readers.
    const who = name => {
        const head = document.createElement("p");
        head.className = "member-menu-who mb-1 max-w-[16rem] break-all border-b border-slate-100 px-4 py-2 text-sm font-semibold text-slate-900";
        head.setAttribute("aria-hidden", "true");
        head.textContent = name.dataset.memberName;
        if (name.dataset.memberLevel) {
            const level = document.createElement("span");
            level.className = "text-mark ml-1.5 whitespace-nowrap font-medium text-faint";
            level.textContent = name.dataset.memberLevel;
            head.append(level);
        }
        return head;
    };
    // "프로필 보기": the member's profile text in a small dialog, read only now (GET /members/{key}/profile). Web
    // addresses come as separate pieces and become links, and plain text is only ever set as text. Nothing to show (private,
    // empty or no longer there) leaves the dialog empty rather than showing an error.
    const showProfile = async (address, nickname) => {
        const dialog = document.createElement("dialog");
        dialog.className = "member-profile w-[min(24rem,calc(100%-2rem))] rounded-2xl p-0 shadow-xl backdrop:bg-slate-900/40";
        dialog.setAttribute("aria-labelledby", "member-profile-title");
        const box = document.createElement("div");
        box.className = "p-6";
        const title = document.createElement("h2");
        title.id = "member-profile-title";
        title.className = "text-lg font-bold text-slate-900";
        title.textContent = `${nickname} 프로필`;
        const text = document.createElement("div");
        text.className = "member-profile-text mt-3 min-h-[3rem] whitespace-pre-wrap break-words text-sm leading-relaxed text-slate-700";
        const actions = document.createElement("form");
        actions.method = "dialog";
        actions.className = "mt-5 flex justify-end";
        const done = document.createElement("button");
        done.type = "submit";
        done.className = "rounded-lg border border-slate-300 px-4 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50";
        done.textContent = "닫기";
        actions.append(done);
        box.append(title, text, actions);
        dialog.append(box);
        dialog.addEventListener("close", () => dialog.remove());
        dialog.addEventListener("click", event => {
            if (event.target === dialog) {
                dialog.close();
            }
        });
        document.body.append(dialog);
        dialog.showModal();
        try {
            const response = await fetch(address, {headers: {Accept: "application/json"}});
            const profile = response.ok ? await response.json() : {parts: []};
            if (profile.html) {
                // Written in the web editor: made by the site of what it knows (service/editor/RichDocuments).
                text.classList.replace("whitespace-pre-wrap", "rich-content");
                text.innerHTML = profile.html;
                return;
            }
            for (const part of profile.parts || []) {
                if (part.href && /^https?:\/\//i.test(part.href)) {
                    const link = document.createElement("a");
                    link.href = part.href;
                    link.textContent = part.text;
                    link.target = "_blank";
                    link.rel = "nofollow ugc noopener noreferrer";
                    link.className = "short-address text-indigo-700 underline";
                    text.append(link);
                } else {
                    text.append(document.createTextNode(part.text));
                }
            }
        } catch {
            // Shown empty.
        }
    };
    const open = name => {
        close();
        menu = document.createElement("div");
        menu.className = "member-menu fixed z-50 rounded-md bg-white py-1 shadow-lg ring-1 ring-slate-200";
        menu.setAttribute("role", "menu");
        if (name.dataset.memberRules) {
            // Nothing to choose, only to read: a dialog, not a menu.
            menu.setAttribute("role", "dialog");
            menu.tabIndex = -1;
            menu.classList.add("max-w-[16rem]");
            const rules = document.createElement("div");
            rules.className = "member-rules space-y-1.5 px-4 pb-2 pt-1 text-sm leading-relaxed text-slate-700";
            for (const sentence of name.dataset.memberRules.split("\n")) {
                const line = document.createElement("p");
                line.textContent = sentence;
                rules.append(line);
            }
            menu.append(rules);
        }
        if (name.dataset.memberGone) {
            // A withdrawn member's name (their posts keep the nickname they had): nothing to open, only this note.
            const note = document.createElement("span");
            note.textContent = "탈퇴한 회원입니다";
            note.setAttribute("role", "menuitem");
            note.setAttribute("aria-disabled", "true");
            note.tabIndex = -1;
            note.className = "member-menu-item block whitespace-nowrap px-4 py-2 text-sm text-slate-500";
            menu.append(note);
        }
        if (!name.dataset.memberGone) {
            menu.prepend(who(name));
            menu.setAttribute("aria-label", [name.dataset.memberName, name.dataset.memberLevel].filter(Boolean).join(" "));
        }
        if (name.dataset.memberMessage) {
            menu.append(item("쪽지 쓰기", name.dataset.memberMessage, true));
        }
        if (name.dataset.memberGift) {
            menu.append(item("포인트 선물하기", name.dataset.memberGift, false));
        }
        if (name.dataset.memberPosts) {
            menu.append(item("작성글 보기", name.dataset.memberPosts, false));
        }
        if (name.dataset.memberCollection) {
            menu.append(item("모음 바로가기", name.dataset.memberCollection, false));
        }
        if (name.dataset.memberProfile) {
            const link = item("프로필 보기", name.dataset.memberProfile, false);
            link.addEventListener("click", event => {
                event.preventDefault();
                const address = name.dataset.memberProfile;
                const nickname = name.dataset.memberName || name.textContent.trim();
                close();
                showProfile(address, nickname);
            });
            menu.append(link);
        }
        if (name.dataset.memberBlock) {
            menu.append(item(name.dataset.memberBlocked ? "차단 풀기" : "차단하기", name.dataset.memberBlock, true));
        }
        document.body.append(menu);
        const box = name.getBoundingClientRect();
        // Under the name, or above it when it would run past the bottom of the window.
        const below = box.bottom + 4 + menu.offsetHeight <= window.innerHeight;
        menu.style.top = `${Math.round(below ? box.bottom + 4 : Math.max(4, box.top - 4 - menu.offsetHeight))}px`;
        menu.style.left = `${Math.round(Math.min(box.left, window.innerWidth - menu.offsetWidth - 8))}px`;
        owner = name;
        owner.setAttribute("aria-expanded", "true");
        (menu.querySelector("[role=menuitem]") ?? menu).focus({preventScroll: true});
    };
    document.addEventListener("click", event => {
        // A visitor's name (fragments/member, member-plain) inside a row's link: clicking it does nothing.
        if (event.target.closest?.(".member-plain")) {
            event.preventDefault();
            return;
        }
        const name = event.target.closest?.(".member-name");
        if (name) {
            event.preventDefault();
            event.stopPropagation();
            if (owner === name) {
                close();
            } else {
                open(name);
            }
        } else if (menu && !menu.contains(event.target)) {
            close();
        }
    }, true);
    document.addEventListener("keydown", event => {
        const name = event.target.closest?.(".member-name");
        if (name && (event.key === "Enter" || event.key === " ")) {
            event.preventDefault();
            open(name);
        } else if (event.key === "Escape" && menu) {
            const back = owner;
            close();
            back?.focus();
        }
    });
    window.addEventListener("scroll", close, {passive: true});
})();

// In the message window: keep the ✉ and 알림 badges of the page that opened it in step with the unread counts (reading a
// message reads its notification too), and offer to close the window.
const { unreadCount, unreadNotifications } = document.body.dataset;
if (unreadCount !== undefined && window.opener && !window.opener.closed) {
    const showUnread = (badges, unread) => {
        const count = Number(unread);
        for (const badge of window.opener.document.querySelectorAll(badges)) {
            badge.textContent = count > 99 ? "99+" : String(count);
            badge.hidden = count === 0;
            // The link's name says the number too ("쪽지 (안 읽은 쪽지 3통)").
            const link = badge.closest("a[aria-label][title]");
            link?.setAttribute("aria-label", count === 0 ? link.title : link.getAttribute("aria-label").replace(/\d+/, count));
        }
    };
    try {
        showUnread("[data-unread-badge]", unreadCount);
        if (unreadNotifications !== undefined) {
            showUnread("[data-notification-badge]", unreadNotifications);
        }
    } catch {
        // The opener has moved to another site; nothing to update.
    }
    const close = document.querySelector("#popup-close");
    if (close) {
        close.hidden = false;
        close.addEventListener("click", () => window.close());
    }
}

// The footer's current time in the service time zone (fragments/footer.html), ticking each second. The server leaves
// it out so a visitor's unchanged page can be answered "not changed".
const siteNow = document.querySelector("#site-time [data-zone]");
if (siteNow) {
    try {
        const format = new Intl.DateTimeFormat("en-CA", {
            timeZone: siteNow.dataset.zone, hourCycle: "h23", year: "numeric", month: "2-digit", day: "2-digit",
            hour: "2-digit", minute: "2-digit", second: "2-digit"
        });
        const show = () => {
            const part = Object.fromEntries(format.formatToParts(new Date()).map(each => [each.type, each.value]));
            siteNow.textContent = `${part.year}-${part.month}-${part.day} ${part.hour}:${part.minute}:${part.second}`;
        };
        show();
        siteNow.closest(".site-now").hidden = false;
        window.setInterval(show, 1000);
    } catch (unknownZone) {
        // A zone this browser does not know: the zone name alone stays.
    }
}

// A row of links that scrolls sideways on phones (a group's boards, 마이페이지's tabs, the search's boards) starts at the
// current page's one when that would be out of sight. Only the row moves, not the page.
for (const current of document.querySelectorAll('nav > a[aria-current="page"]')) {
    const row = current.parentElement;
    const area = row.getBoundingClientRect();
    const item = current.getBoundingClientRect();
    if (row.scrollWidth > row.clientWidth && (item.left < area.left || item.right > area.right)) {
        row.scrollLeft += item.left - area.left - (row.clientWidth - item.width) / 2;
    }
}

// Login links (sidebar, "로그인하면 …" notes) bring the member back to this page once signed in: the address is added
// as ?next= when the link is followed, so the page itself stays the same for every visitor. The server only takes a
// page of this site (LoginPageController). A link marked data-return-to="#place" comes back to that place on the page.
document.addEventListener("click", event => {
    const link = event.target.closest?.("a[href]");
    if (!link || link.origin !== location.origin || link.pathname !== "/login" || link.search
            || ["/login", "/register", "/find-id", "/find-password"].includes(location.pathname)) {
        return;
    }
    link.search = "?next=" + encodeURIComponent(location.pathname + location.search + (link.dataset.returnTo ?? ""));
});

// 글쓰기, 답글 and 끌어 올리기 (links marked data-write-link) are asked the same way: a member who may not write yet is told
// from when they may, beside the button, before anything is written (WriteRefusalController).
// A secret post's title in a list (fragments/board :: closedMark, or a closed trade's letter in its place) that this reader may not open: they stay on the page and
// a toast by the title says why, instead of a page that says only that. The lists are the same for everyone, so the
// server is asked when the title is pressed (SecretPostController); when it opens, or cannot be asked, the link goes on
// as any. A new tab or window is not asked for: its page tells.
{
    let asked = null;
    let opening = false;
    document.addEventListener("click", async event => {
        const link = event.target.closest?.("a[href]");
        const title = link?.querySelector(".secret-mark, .confirmed-mark, .past-box.is-closed")?.parentElement;
        if (opening || event.defaultPrevented || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey
                || !link || link.target || link.origin !== location.origin
                || !(title ? /\/boards\/[^/]+\/\d+$/.test(link.pathname) : "writeLink" in link.dataset)) {
            return;
        }
        event.preventDefault();
        if (asked === link) {
            return;
        }
        asked = link;
        let refusal = null;
        try {
            const answer = await fetch(link.pathname + "?refusal", {headers: {Accept: "application/json"}});
            const said = answer.status === 200 ? await answer.json() : null;
            refusal = said?.reason ? [said.reason, said.then] : said?.message;
        } catch {
            // Not reached or not understood: the post's page tells.
        }
        if (asked !== link) {
            return;  // Another title was pressed meanwhile.
        }
        asked = null;
        if (refusal) {
            window.javaboardToast(refusal, title ?? link, link);
            return;
        }
        opening = true;
        try {
            link.click();
        } finally {
            opening = false;
        }
    });
}

// A form that came back with a box marked wrong (aria-invalid) has the first brought into sight, with the cursor in it. A post
// and a comment do so themselves (form-errors.js).
window.addEventListener("load", () => {
    const wrong = [...document.querySelectorAll("form[method=post]:not([data-keep-post], .comment-form) :is(input, select, textarea, fieldset)[aria-invalid=true]")]
        .find(box => box.getClientRects().length > 0);
    if (wrong && !wrong.closest("dialog")) {
        wrong.scrollIntoView({block: "center"});
        (wrong.matches("fieldset") ? wrong.querySelector("input") : wrong)?.focus({preventScroll: true});
    }
});
