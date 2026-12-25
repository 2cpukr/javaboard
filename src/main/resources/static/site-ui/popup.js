"use strict";

// Popup notices (fragments/popup, popup/window.html). On a site page each due popup is a closed <dialog>; it opens
// unless the visitor chose "다시 보지 않기" for it, edited since or not (kept in localStorage until the chosen day ends).
// A WINDOW popup opens /popups/{id} in its own window at its size and position; when the browser blocks that, and on
// phones, it opens as a layer like a LAYER popup. A layer is a non-modal dialog (the page and other popups stay
// usable) placed by its distance from the top and, across, from the middle of the screen, so it stands over the same
// part of the page on every monitor (none, and always on phones: centered, several popups stepped aside), and kept
// inside the screen. A
// TOP_BAR popup is a bar moved to the very top of the page, pushing the header and the page down.
// Sizes, positions and backgrounds are set through the style object, never style attributes (Content-Security-Policy).
// Shown popups, link clicks and "다시 보지 않기" are reported for the daily statistics, each once a day per browser (the
// browser remembers what it reported, today.js, so people behind one address count apart); the popup window reports itself.
(() => {
    const HIDDEN = "javaboard.popup.hidden.";
    const COUNTED = "javaboard.popup.counted.";
    const MARGIN = 8;
    const STEP = 30;
    const LOWEST = 1000; // The z-index of the layer under the others.
    // An administrator's preview (popup/draft.html): opened as a layer whatever this browser remembers, without taking
    // the focus from the form, reporting nothing.
    const drawing = document.body.dataset.popupDrawing !== undefined;
    const narrow = window.matchMedia("(max-width: 640px)");

    const hiddenNow = key => !drawing && window.javaboardToday.kept(HIDDEN + key);

    // Whether this browser does this to the popup for the first time today (by its number: a popup changed during the
    // day is still the same one in the statistics).
    const firstToday = (box, what) => window.javaboardToday.first(`${COUNTED}${box.dataset.popup}.${what}`);

    function report(box, what) {
        if (!drawing && navigator.sendBeacon && firstToday(box, what)) {
            navigator.sendBeacon(`${box.dataset.report}/${what}`);
        }
    }

    // The one picture a popup is: "background" without a body, or the image a body is nothing but; null for others.
    function onlyPicture(box) {
        const body = box.querySelector(".popup-body");
        const inside = body.querySelectorAll("img, iframe, video, table, hr");
        if (body.textContent.trim() !== "" || inside.length > 1) {
            return null;
        }
        if (box.dataset.background) {
            return inside.length ? null : "background";
        }
        return inside[0]?.tagName === "IMG" ? inside[0] : null;
    }

    function whenRead(image, then) {
        if (image.complete && image.naturalWidth) {
            then();
        } else {
            image.addEventListener("load", then, { once: true });
        }
    }

    // The popup's picture (data-fill): filling it, its edges cut where the proportions differ, or in its own size in the
    // middle, cut where it is larger. A body of nothing but an image has no margin and no scroll bar. scale: how much
    // smaller than its set size the popup is drawn.
    function drawPicture(box, scale) {
        const body = box.querySelector(".popup-body");
        const fill = box.dataset.fill === "true";
        if (box.dataset.background) {
            body.style.backgroundImage = `url("${box.dataset.background}")`;
            if (!fill) {
                Object.assign(body.style, { backgroundRepeat: "no-repeat", backgroundSize: "auto" });
                if (scale < 1) {
                    const image = new Image();
                    image.src = box.dataset.background;
                    whenRead(image, () => { body.style.backgroundSize = `${image.naturalWidth * scale}px`; });
                }
            }
        }
        const image = onlyPicture(box);
        if (!image) {
            return;
        }
        body.style.overflow = "hidden";
        if (image === "background") {
            return;
        }
        body.style.position = "relative";
        Object.assign(image.style, { position: "absolute", maxWidth: "none", maxHeight: "none", margin: "0", borderRadius: "0" });
        if (fill) {
            Object.assign(image.style, { inset: "0", width: "100%", height: "100%", objectFit: "cover" });
        } else {
            // The width attribute is the file's; naturalWidth may be of a smaller copy (srcset).
            whenRead(image, () => Object.assign(image.style, { top: "50%", left: "50%", transform: "translate(-50%, -50%)",
                width: `${(Number(image.getAttribute("width")) || image.naturalWidth) * scale}px`, height: "auto" }));
        }
    }

    // The bar and the link of a popup; close() closes the layer or the window.
    function wire(box, close, inWindow) {
        box.querySelector(".popup-close").addEventListener("click", () => {
            if (box.querySelector(".popup-hide")?.checked && !drawing) {
                window.javaboardToday.keep(HIDDEN + box.dataset.key, Number(box.dataset.hideDays));
                report(box, "hidden");
            }
            close();
        });
        const body = box.querySelector(".popup-body");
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

    const placed = dialog => !narrow.matches && Boolean(dialog.dataset.top || dialog.dataset.offsetX);

    function place(dialog, step) {
        let width = Math.min(Number(dialog.dataset.width), window.innerWidth - 2 * MARGIN);
        let height = Math.min(Number(dialog.dataset.height), window.innerHeight - 2 * MARGIN);
        let scale = 1;
        if (onlyPicture(dialog)) {
            // Smaller on a small screen in both directions, less the bar, so no more of the picture is cut there.
            const bar = dialog.querySelector(".popup-bar").offsetHeight;
            scale = Math.min(width / Number(dialog.dataset.width),
                (height - bar) / Math.max(1, Number(dialog.dataset.height) - bar));
            width = Number(dialog.dataset.width) * scale;
            height = (Number(dialog.dataset.height) - bar) * scale + bar;
        }
        const top = placed(dialog) && dialog.dataset.top ? Number(dialog.dataset.top)
            : (window.innerHeight - height) / 2 + step * STEP;
        // Of the page without its scroll bar, as its content is centered.
        const left = (document.documentElement.clientWidth - width) / 2
            + (placed(dialog) ? Number(dialog.dataset.offsetX ?? 0) : step * STEP);
        drawPicture(dialog, scale);
        dialog.style.width = `${width}px`;
        dialog.style.height = `${height}px`;
        dialog.style.top = `${Math.max(MARGIN, Math.min(top, window.innerHeight - height - MARGIN))}px`;
        dialog.style.left = `${Math.max(MARGIN, Math.min(left, window.innerWidth - width - MARGIN))}px`;
    }

    function openLayer(dialog, step) {
        wire(dialog, () => dialog.close(), false);
        dialog.addEventListener("keydown", event => {
            if (event.key === "Escape") {
                dialog.close();
            }
        });
        if (drawing) {
            dialog.open = true; // show() would move the focus.
            place(dialog, step);
        } else {
            dialog.show();
            place(dialog, step);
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
        const left = (screen.availLeft ?? 0) + Math.max(0, (screen.availWidth - width) / 2 + Number(dialog.dataset.offsetX ?? 0));
        const top = dialog.dataset.top ? Number(dialog.dataset.top)
            : (screen.availTop ?? 0) + Math.max(0, (screen.availHeight - height) / 2);
        const opened = window.open(dialog.dataset.report, `javaboard-popup-${dialog.dataset.popup}`,
            `popup=yes,width=${width},height=${height},left=${left},top=${top},scrollbars=yes,resizable=yes`);
        return Boolean(opened);
    }

    // The popup's own window.
    const page = document.body;
    if (page.classList.contains("popup-window")) {
        drawPicture(page, 1);
        wire(page, () => window.close(), true);
        report(page, "seen");
        return;
    }

    // Bars across the top (TOP_BAR): moved to the start of the page in their order, so they push it down.
    const bars = [...document.querySelectorAll("div.site-popup-top")].filter(bar => !hiddenNow(bar.dataset.key));
    for (const bar of bars.reverse()) {
        page.prepend(bar);
        drawPicture(bar, 1);
        wire(bar, () => bar.remove(), false);
        bar.classList.remove("hidden");
        report(bar, "seen");
    }

    // The first popup of the administrator's list opens last, on top of the others.
    let step = 0;
    let layer = LOWEST;
    for (const dialog of [...document.querySelectorAll("dialog.site-popup")].reverse()) {
        if (hiddenNow(dialog.dataset.key)) {
            continue;
        }
        if (dialog.dataset.type === "WINDOW" && openWindow(dialog)) {
            continue;
        }
        dialog.style.zIndex = String(layer++);
        openLayer(dialog, placed(dialog) ? 0 : step++);
    }
})();
