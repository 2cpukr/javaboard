"use strict";

// Shared by every site page (fragments/head.html).

// Forms marked data-confirm (deleting a post, removing messages, blocking a member) ask before they are sent, in a small
// box by the pressed button that looks like the editor's address box (rich.css, .rich-ask); a button marked
// data-no-confirm sends the same form elsewhere without asking (keeping the checked messages of a box). Escape, 취소 and
// a press elsewhere close the box and send nothing.
(() => {
    const GAP = 8;
    const EDGE = 8;
    let asking = null;
    let agreed = null;
    const ask = (anchor, message, onAgree) => {
        const again = asking?.anchor === anchor;
        asking?.close();
        if (again) {
            return;
        }
        const box = document.createElement("div");
        box.className = "rich-ask confirm-ask";
        box.setAttribute("role", "alertdialog");
        box.setAttribute("aria-labelledby", "confirm-ask-text");
        const text = document.createElement("p");
        text.id = "confirm-ask-text";
        text.className = "confirm-ask-text";
        text.textContent = message;
        const row = document.createElement("div");
        row.className = "rich-ask-buttons";
        const button = (label, className, run) => {
            const element = document.createElement("button");
            element.type = "button";
            element.className = `rich-ask-button ${className}`;
            element.textContent = label;
            element.addEventListener("click", run);
            row.append(element);
            return element;
        };
        const back = () => {
            close();
            anchor.focus();
        };
        const no = button("취소", "confirm-ask-no", back);
        const yes = button("확인", "rich-ask-put confirm-ask-yes", () => {
            back();
            onAgree();
        });
        box.append(text, row);

        // Under the button, or above it when it would run past the bottom of the window, its point at the button. The
        // box lies on the page (not the window), so it moves with the button when the page scrolls.
        const place = () => {
            const at = anchor.getBoundingClientRect();
            const width = document.documentElement.clientWidth;
            const middle = at.left + at.width / 2;
            const left = Math.max(EDGE, Math.min(middle - box.offsetWidth / 2, width - box.offsetWidth - EDGE));
            const above = at.bottom + GAP + box.offsetHeight > window.innerHeight && at.top - GAP - box.offsetHeight >= 0;
            const top = above ? at.top - GAP - box.offsetHeight : at.bottom + GAP;
            box.classList.toggle("is-above", above);
            box.style.setProperty("--ask-top", `${top + window.scrollY}px`);
            box.style.setProperty("--ask-left", `${left + window.scrollX}px`);
            box.style.setProperty("--ask-point", `${Math.max(14, Math.min(middle - left, box.offsetWidth - 14))}px`);
        };
        const outside = event => {
            if (!box.contains(event.target) && !anchor.contains(event.target)) {
                close();
            }
        };
        function close() {
            box.remove();
            document.removeEventListener("pointerdown", outside, true);
            window.removeEventListener("resize", place);
            asking = null;
        }
        box.addEventListener("keydown", event => {
            if (event.key === "Escape") {
                event.preventDefault();
                back();
            } else if (event.key === "Tab") {
                event.preventDefault();
                (document.activeElement === yes ? no : yes).focus();
            } else if (event.repeat) {
                // Enter still held down from pressing the button itself is not an answer.
                event.preventDefault();
            }
        });
        document.body.append(box);
        place();
        document.addEventListener("pointerdown", outside, true);
        window.addEventListener("resize", place);
        asking = {anchor, close};
        yes.focus({preventScroll: true});
        box.scrollIntoView({block: "nearest"});
    };
    for (const form of document.querySelectorAll("form[data-confirm]")) {
        form.addEventListener("submit", event => {
            const pressed = event.submitter;
            if (agreed === form || pressed?.hasAttribute("data-no-confirm")) {
                return;
            }
            event.preventDefault();
            ask(pressed ?? form, form.dataset.confirm, () => {
                agreed = form;
                try {
                    form.requestSubmit(pressed);
                } finally {
                    agreed = null;
                }
            });
        });
    }
})();

// The sidebar menu (fragments/sidebar-parts :: menu) starts folded on phones (hidden, lg:block on wide screens); its
// 메뉴 button, hidden until this script runs, opens and closes it. Only the "hidden" class changes, so a menu closed
// on a phone still shows once the window is wide. A site's own folded part works the same way with a button marked
// data-fold-toggle (for example a footer folded on phones): <button data-fold-toggle aria-controls="id"
// aria-expanded="false" hidden> and the part with class "hidden lg:block". With data-fold-src="/address" the part is
// empty in the page and its contents are fetched from that address the first time it is opened (the footer of a
// phone's page, /site-footer), or at once when the button is not shown (a phone browser on a wide screen).
for (const toggle of document.querySelectorAll("button[aria-controls][aria-expanded]#board-menu-toggle, button[aria-controls][aria-expanded][data-fold-toggle]")) {
    const part = document.getElementById(toggle.getAttribute("aria-controls"));
    if (!part) {
        continue;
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
}

// The new-notifications notice after signing in (fragments/notification :: loginAlert).
document.querySelector("dialog[data-auto-open]")?.showModal();

// Links marked data-popup (the ✉ links, "쪽지" next to a name) open in the one message window. On narrow screens,
// or when the browser blocks popups, the link's own target="_blank" opens it as a tab instead (rel="opener", same
// site, so the tab can still update the badge below). The window opens at the top left of this browser window (not of
// the whole screen), a little inside it.
const MESSAGE_WINDOW = "javaboard-messages";
const MESSAGE_WINDOW_INSET = 40;
// The window opens at the height it last fitted itself to (below), so it does not open big and then shrink. The first
// time, before any height is known, it opens at a height that suits a short list.
const MESSAGE_WINDOW_HEIGHT = "javaboard.messageWindowHeight";
const MESSAGE_WINDOW_MIN_HEIGHT = 480;
const messageWindowHeight = () => {
    let stored = NaN;
    try {
        stored = Number(localStorage.getItem(MESSAGE_WINDOW_HEIGHT));
    } catch (error) {
        // Storage can be switched off; the first-time height is used.
    }
    const height = Number.isFinite(stored) && stored > 0 ? stored : 600;
    return Math.round(Math.min(screen.availHeight, Math.max(MESSAGE_WINDOW_MIN_HEIGHT, height)));
};
const narrow = window.matchMedia("(max-width: 640px)");
const openInMessageWindow = (link, event) => {
    if (narrow.matches || event.ctrlKey || event.metaKey || event.shiftKey) {
        return;
    }
    const left = Math.round(window.screenX + MESSAGE_WINDOW_INSET);
    const top = Math.round(window.screenY + MESSAGE_WINDOW_INSET);
    const popup = window.open(link.href, MESSAGE_WINDOW,
        `width=760,height=${messageWindowHeight()},left=${left},top=${top},scrollbars=yes,resizable=yes`);
    if (popup) {
        event.preventDefault();
        popup.focus();
    }
};
for (const link of document.querySelectorAll("a[data-popup]")) {
    link.addEventListener("click", event => openInMessageWindow(link, event));
}

// Clicking a member's name (fragments/member :: name) opens a small menu under it: 쪽지 보내기, 포인트 선물하기 and 차단하기 or
// 차단 풀기 (in the message window) and 작성글 보기, from its data-member-* links, which name the member only by public id (a withdrawn member's
// name, data-member-gone, says only "탈퇴한 회원입니다"). One menu for the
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
    // "프로필 보기": the member's profile text in a small dialog, read only now (GET /members/{key}/profile). Web
    // addresses come as separate pieces and become links; text is only ever set as text. Nothing to show (private,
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
        const text = document.createElement("p");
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
            for (const part of profile.parts || []) {
                if (part.href && /^https?:\/\//i.test(part.href)) {
                    const link = document.createElement("a");
                    link.href = part.href;
                    link.textContent = part.text;
                    link.target = "_blank";
                    link.rel = "nofollow ugc noopener noreferrer";
                    link.className = "text-indigo-700 underline";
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
        if (name.dataset.memberMessage) {
            menu.append(item("쪽지 보내기", name.dataset.memberMessage, true));
        }
        if (name.dataset.memberGift) {
            menu.append(item("포인트 선물하기", name.dataset.memberGift, false));
        }
        if (name.dataset.memberPosts) {
            menu.append(item("작성글 보기", name.dataset.memberPosts, false));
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
        menu.querySelector("[role=menuitem]")?.focus();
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

// In the message window: keep the ✉ badge of the page that opened it in step with the unread count, and offer to
// close the window.
const unread = document.body.dataset.unreadCount;
if (unread !== undefined && window.opener && !window.opener.closed) {
    try {
        for (const badge of window.opener.document.querySelectorAll("[data-unread-badge]")) {
            const count = Number(unread);
            badge.textContent = count > 99 ? "99+" : String(count);
            badge.hidden = count === 0;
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

// The message window opened above fits its height to the page, so a longer list (site setting message.page_size)
// makes it taller, within the screen. A tab cannot be resized and is left alone.
if (unread !== undefined && window.name === MESSAGE_WINDOW && window.opener) {
    window.addEventListener("load", () => {
        const content = [...document.body.children].reduce((sum, element) => sum + element.offsetHeight, 0);
        const frame = window.outerHeight - window.innerHeight;
        const wanted = Math.min(screen.availHeight, Math.max(MESSAGE_WINDOW_MIN_HEIGHT, content + frame));
        if (Math.abs(wanted - window.outerHeight) > 8) {
            window.resizeTo(window.outerWidth, wanted);
        }
        try {
            localStorage.setItem(MESSAGE_WINDOW_HEIGHT, String(wanted));
        } catch (error) {
            // Without storage the next window opens at the first-time height.
        }
    });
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
// page of this site (LoginPageController).
document.addEventListener("click", event => {
    const link = event.target.closest?.("a[href]");
    if (!link || link.origin !== location.origin || link.pathname !== "/login" || link.search
            || ["/login", "/register", "/find-id", "/find-password"].includes(location.pathname)) {
        return;
    }
    link.search = "?next=" + encodeURIComponent(location.pathname + location.search);
});
