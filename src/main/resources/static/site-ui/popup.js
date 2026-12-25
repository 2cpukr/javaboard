"use strict";

// Popup notices (fragments/popup, popup/window.html). On a site page each due popup is a closed <dialog>; it opens
// unless the visitor chose "다시 보지 않기" for this version of it (kept in localStorage until the chosen day ends).
// A WINDOW popup opens /popups/{id} in its own window at its size and position; when the browser blocks that, and on
// phones, it opens as a layer like a LAYER popup. A layer is a non-modal dialog (the page and other popups stay
// usable) placed by its pixel position (none: centered, several popups stepped aside) and kept inside the screen. A
// TOP_BAR popup is a bar moved to the very top of the page, pushing the header and the page down.
// Sizes, positions and backgrounds are set through the style object, never style attributes (Content-Security-Policy).
// Shown popups, link clicks and "다시 보지 않기" are reported for the daily statistics, each once a day per browser (the
// browser remembers what it reported, so people behind one address count apart); the popup window reports itself.
(() => {
    const KEPT = "javaboard.popup.";
    const HIDDEN = `${KEPT}hidden.`;
    const COUNTED = `${KEPT}counted.`;
    const MARGIN = 8;
    const STEP = 30;
    // An administrator's preview (popup/draft.html): opened as a layer whatever this browser remembers, without taking
    // the focus from the form, reporting nothing.
    const drawing = document.body.dataset.popupDrawing !== undefined;
    const narrow = window.matchMedia("(max-width: 640px)");

    function hiddenNow(key) {
        if (drawing) {
            return false;
        }
        try {
            return Number(localStorage.getItem(HIDDEN + key) || 0) > Date.now();
        } catch {
            return false;
        }
    }

    // Kept until the end of the day after days - 1 more days ("오늘 하루" ends at midnight), in the visitor's own clock.
    function keep(kept, days) {
        const until = new Date();
        until.setHours(24, 0, 0, 0);
        until.setDate(until.getDate() + days - 1);
        try {
            for (let i = localStorage.length - 1; i >= 0; i--) {
                const name = localStorage.key(i);
                if (name?.startsWith(KEPT) && Number(localStorage.getItem(name)) <= Date.now()) {
                    localStorage.removeItem(name);
                }
            }
            localStorage.setItem(kept, String(until.getTime()));
        } catch {
            // Storage is off: the popup shows, and counts, again next time.
        }
    }

    // Whether this browser does this to the popup for the first time today (by its number: a popup changed during the
    // day is still the same one in the statistics).
    function firstToday(box, what) {
        const kept = `${COUNTED}${box.dataset.popup}.${what}`;
        try {
            if (Number(localStorage.getItem(kept) || 0) > Date.now()) {
                return false;
            }
        } catch {
            return true;
        }
        keep(kept, 1);
        return true;
    }

    function report(box, what) {
        if (!drawing && navigator.sendBeacon && firstToday(box, what)) {
            navigator.sendBeacon(`${box.dataset.report}/${what}`);
        }
    }

    // The bar and the link of a popup; close() closes the layer or the window.
    function wire(box, close, inWindow) {
        box.querySelector(".popup-close").addEventListener("click", () => {
            if (box.querySelector(".popup-hide")?.checked && !drawing) {
                keep(HIDDEN + box.dataset.key, Number(box.dataset.hideDays));
                report(box, "hidden");
            }
            close();
        });
        const body = box.querySelector(".popup-body");
        const background = box.dataset.background;
        if (background) {
            body.style.backgroundImage = `url("${background}")`;
        }
        if (!box.dataset.click) {
            return;
        }
        const follow = event => {
            if (event.target.closest("a, button, input, label, iframe")) {
                return;
            }
            const link = box.dataset.click + (!drawing && firstToday(box, "click") ? "" : "?again=true");
            if (box.dataset.newWindow === "true") {
                window.open(link, "_blank", "noopener");
            } else if (inWindow && window.opener && !window.opener.closed) {
                window.opener.location.assign(link);
                window.close();
            } else {
                window.location.assign(link);
            }
        };
        body.addEventListener("click", follow);
        body.addEventListener("keydown", event => {
            if (event.key === "Enter") {
                follow(event);
            }
        });
    }

    function place(dialog, step) {
        const width = Math.min(Number(dialog.dataset.width), window.innerWidth - 2 * MARGIN);
        const height = Math.min(Number(dialog.dataset.height), window.innerHeight - 2 * MARGIN);
        const top = dialog.dataset.top ? Number(dialog.dataset.top) : (window.innerHeight - height) / 2 + step * STEP;
        const left = dialog.dataset.left ? Number(dialog.dataset.left) : (window.innerWidth - width) / 2 + step * STEP;
        dialog.style.width = `${width}px`;
        dialog.style.height = `${height}px`;
        dialog.style.top = `${Math.max(MARGIN, Math.min(top, window.innerHeight - height - MARGIN))}px`;
        dialog.style.left = `${Math.max(MARGIN, Math.min(left, window.innerWidth - width - MARGIN))}px`;
        dialog.style.zIndex = String(1000 + step);
    }

    function openLayer(dialog, step) {
        place(dialog, step);
        wire(dialog, () => dialog.close(), false);
        dialog.addEventListener("keydown", event => {
            if (event.key === "Escape") {
                dialog.close();
            }
        });
        if (drawing) {
            dialog.open = true; // show() would move the focus.
        } else {
            dialog.show();
            dialog.querySelector(".popup-close").focus({ preventScroll: true });
        }
        report(dialog, "seen");
    }

    function openWindow(dialog) {
        if (drawing || narrow.matches) {
            return false;
        }
        const width = Number(dialog.dataset.width);
        const height = Number(dialog.dataset.height);
        const left = dialog.dataset.left ? Number(dialog.dataset.left)
            : (screen.availLeft ?? 0) + Math.max(0, (screen.availWidth - width) / 2);
        const top = dialog.dataset.top ? Number(dialog.dataset.top)
            : (screen.availTop ?? 0) + Math.max(0, (screen.availHeight - height) / 2);
        const opened = window.open(dialog.dataset.report, `javaboard-popup-${dialog.dataset.popup}`,
            `popup=yes,width=${width},height=${height},left=${left},top=${top},scrollbars=yes,resizable=yes`);
        return Boolean(opened);
    }

    // The popup's own window.
    const page = document.body;
    if (page.classList.contains("popup-window")) {
        wire(page, () => window.close(), true);
        report(page, "seen");
        return;
    }

    // Bars across the top (TOP_BAR): moved to the start of the page in their order, so they push it down.
    const bars = [...document.querySelectorAll("div.site-popup-top")].filter(bar => !hiddenNow(bar.dataset.key));
    for (const bar of bars.reverse()) {
        page.prepend(bar);
        wire(bar, () => bar.remove(), false);
        bar.classList.remove("hidden");
        report(bar, "seen");
    }

    let step = 0;
    for (const dialog of document.querySelectorAll("dialog.site-popup")) {
        if (hiddenNow(dialog.dataset.key)) {
            continue;
        }
        if (dialog.dataset.type === "WINDOW" && openWindow(dialog)) {
            continue;
        }
        openLayer(dialog, dialog.dataset.top || dialog.dataset.left ? 0 : step++);
    }
})();
