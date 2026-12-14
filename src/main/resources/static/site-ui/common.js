"use strict";

// Shared by every site page (fragments/head.html).

// Forms marked data-confirm (deleting a post, removing messages, blocking a member) ask before they are sent.
for (const form of document.querySelectorAll("form[data-confirm]")) {
    form.addEventListener("submit", event => {
        if (!window.confirm(form.dataset.confirm)) {
            event.preventDefault();
        }
    });
}

// The new-notifications notice after signing in (fragments/notification :: loginAlert).
document.querySelector("dialog[data-auto-open]")?.showModal();

// Links marked data-popup (the ✉ links, "쪽지" next to a name) open in the one message window. On narrow screens,
// or when the browser blocks popups, the link's own target="_blank" opens it as a tab instead (rel="opener", same
// site, so the tab can still update the badge below).
const MESSAGE_WINDOW = "javaboard-messages";
const narrow = window.matchMedia("(max-width: 640px)");
const openInMessageWindow = (link, event) => {
    if (narrow.matches || event.ctrlKey || event.metaKey || event.shiftKey) {
        return;
    }
    const popup = window.open(link.href, MESSAGE_WINDOW, "width=760,height=780,scrollbars=yes,resizable=yes");
    if (popup) {
        event.preventDefault();
        popup.focus();
    }
};
for (const link of document.querySelectorAll("a[data-popup]")) {
    link.addEventListener("click", event => openInMessageWindow(link, event));
}

// Clicking a member's name (fragments/member :: name) opens a small menu under it: 쪽지 보내기 (in the message
// window) and 작성글 보기, from its data-member-* links, which name the member only by public id. One menu for the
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
    const open = name => {
        close();
        menu = document.createElement("div");
        menu.className = "member-menu fixed z-50 rounded-md bg-white py-1 shadow-lg ring-1 ring-slate-200";
        menu.setAttribute("role", "menu");
        if (name.dataset.memberMessage) {
            menu.append(item("쪽지 보내기", name.dataset.memberMessage, true));
        }
        if (name.dataset.memberPosts) {
            menu.append(item("작성글 보기", name.dataset.memberPosts, false));
        }
        document.body.append(menu);
        const box = name.getBoundingClientRect();
        menu.style.top = `${Math.round(box.bottom + 4)}px`;
        menu.style.left = `${Math.round(Math.min(box.left, window.innerWidth - menu.offsetWidth - 8))}px`;
        owner = name;
        owner.setAttribute("aria-expanded", "true");
        menu.querySelector("a")?.focus();
    };
    document.addEventListener("click", event => {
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
        const wanted = Math.min(screen.availHeight, Math.max(480, content + frame));
        if (Math.abs(wanted - window.outerHeight) > 8) {
            window.resizeTo(window.outerWidth, wanted);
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
