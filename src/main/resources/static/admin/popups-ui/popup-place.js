"use strict";

// Where the popup stands, for the form's preview (popup-preview.js): the site's real home page behind it, and moving
// it by dragging.
(() => {
    const MARGIN = 8; // As site-ui/popup.js keeps a layer inside the screen.
    let home;

    // The home page as a guest sees it, read once: without its scripts, so it reports no banner as seen, and marked so
    // the server counts no visit (service/visitor/PreviewRequest). null when the site does not show it (maintenance).
    function readHome(address) {
        home ??= fetch(address, { credentials: "omit", headers: { Accept: "text/html", "X-Javaboard-Preview": "1" } })
            .then(response => response.ok ? response.text() : null)
            .then(html => {
                const page = html && new DOMParser().parseFromString(html, "text/html");
                return page?.querySelector("#site-header") ? page : null;
            })
            .catch(() => null);
        return home;
    }

    // The drawn popup (popup/draft.html) moved onto the home page; the drawing itself, on its plain page, without one.
    async function onHome(address, html) {
        const site = (await readHome(address))?.cloneNode(true);
        if (!site) {
            return html;
        }
        const drawing = new DOMParser().parseFromString(html, "text/html");
        site.querySelectorAll("script, dialog, .site-popup, meta[http-equiv]").forEach(one => one.remove());
        for (const part of site.body.children) {
            part.inert = true; // Only looked at: its links would open real pages in the frame.
        }
        site.documentElement.classList.add("overflow-hidden", "[scrollbar-gutter:auto]");
        site.body.dataset.popupDrawing = "";
        site.body.append(...drawing.querySelectorAll(".site-popup"));
        site.head.append(...drawing.querySelectorAll("script[src*='/site-ui/popup']"));
        return `<!doctype html>${site.documentElement.outerHTML}`;
    }

    // The layer in the frame follows the pointer; moved(top, across) on each step, across from the middle of the
    // screen to the popup's own middle, dropped() at the end.
    function draggable(frame, { started, moved, dropped }) {
        const popup = frame.contentDocument?.querySelector("dialog.site-popup");
        if (!popup) {
            return; // A bar across the top has no place of its own.
        }
        const view = frame.contentWindow;
        Object.assign(popup.style, { cursor: "move", touchAction: "none", userSelect: "none", outline: "3px solid rgb(79 70 229)" });
        popup.addEventListener("dragstart", event => event.preventDefault());
        popup.addEventListener("pointerdown", event => {
            if (event.button !== 0 || event.target.closest("button, input, label")) {
                return;
            }
            event.preventDefault();
            popup.setPointerCapture(event.pointerId);
            started();
            const box = popup.getBoundingClientRect();
            const inside = (value, size, room) => Math.round(Math.max(MARGIN, Math.min(value, room - size - MARGIN)));
            const move = step => {
                const top = inside(box.top + step.clientY - event.clientY, box.height, view.innerHeight);
                const left = inside(box.left + step.clientX - event.clientX, box.width, view.innerWidth);
                popup.style.top = `${top}px`;
                popup.style.left = `${left}px`;
                moved(top, Math.round(left + box.width / 2 - view.innerWidth / 2));
            };
            const end = () => {
                popup.removeEventListener("pointermove", move);
                popup.removeEventListener("pointerup", end);
                popup.removeEventListener("pointercancel", end);
                dropped();
            };
            popup.addEventListener("pointermove", move);
            popup.addEventListener("pointerup", end);
            popup.addEventListener("pointercancel", end);
        });
    }

    window.popupPlace = { onHome, draggable };
})();
