"use strict";

// Popup notices (fragments/popup, popup/window.html). On a site page each due popup is a closed <dialog>; it opens
// unless the visitor chose "다시 보지 않기" for it, edited since or not (kept in localStorage until the chosen day ends),
// or closed it on this visit: in any tab, until no page that has it was opened for an hour. On a page that is filled in
// (<main data-no-popups>: sign-in, sign-up, writing) no layer opens, as it would cover the form; the bars do.
// A WINDOW popup opens /popups/{id} in its own window at its size and position; when the browser blocks that, and on
// phones, it opens as a layer like a LAYER popup. A layer is a non-modal dialog (the page and other popups stay
// usable) placed by its distance from the top and, across, from the middle of the screen, so it stands over the same
// part of the page on every monitor (none, and always on phones: centered, several popups stepped aside), and kept
// inside the screen, also when that is turned or made smaller. A
// TOP_BAR popup is a bar moved to the very top of the page, pushing the header and the page down.
// Sizes, positions and backgrounds are set through the style object, never style attributes (Content-Security-Policy).
// Shown popups and "다시 보지 않기" are reported for the daily statistics, each once a day per browser (today.js); the
// popup window reports itself. Clicks on the popup's own link are counted by the server on their way
// (/popups/{id}/click); those on a link written into the body go straight there, so they are reported.
(() => {
    const HIDDEN = "javaboard.popup.hidden.";
    const CLOSED = "javaboard.popup.closed.";
    const VISIT = 60; // Minutes without a page that has the popup, after which a closed one opens again.
    const COUNTED = "javaboard.popup.counted.";
    const MARGIN = 8;
    const STEP = 30;
    const LOWEST = 1000; // The z-index of the layer under the others.
    // An administrator's preview (popup/draft.html): opened as a layer whatever this browser remembers, without taking
    // the focus from the form, reporting nothing.
    const drawing = document.body.dataset.popupDrawing !== undefined;
    const narrow = window.matchMedia("(max-width: 640px)");

    const closed = box => !drawing && window.javaboardToday.keepFor(CLOSED + box.dataset.key, VISIT);

    function staysAway(box) {
        if (drawing) {
            return false;
        }
        if (window.javaboardToday.kept(CLOSED + box.dataset.key)) {
            closed(box); // Still the same visit.
            return true;
        }
        return window.javaboardToday.kept(HIDDEN + box.dataset.key);
    }

    // Whether this browser does this to the popup for the first time today (by its number: a popup changed during the
    // day is still the same one in the statistics).
    const firstToday = (box, what) => window.javaboardToday.first(`${COUNTED}${box.dataset.popup}.${what}`);

    function report(box, what) {
        if (!drawing && firstToday(box, what)) {
            window.javaboardToday.tell(`${box.dataset.report}/${what}`);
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

    // The bar and the links of a popup; close() closes the layer, the bar or the window. Returns what 닫기 does (also
    // for Esc): it keeps what is checked in the bar, and closes.
    function wire(box, close, inWindow) {
        const done = () => {
            if (box.querySelector(".popup-hide")?.checked && !drawing) {
                window.javaboardToday.keep(HIDDEN + box.dataset.key, Number(box.dataset.hideDays));
                report(box, "hidden");
            }
            closed(box);
            close();
        };
        box.querySelector(".popup-close").addEventListener("click", done);
        const body = box.querySelector(".popup-body");
        // A followed popup is not in the way again on the page it leads to.
        for (const kind of ["click", "auxclick"]) {
            body.addEventListener(kind, event => {
                if (event.button !== 2 && event.target.closest("a[href]")) {
                    closed(box);
                    report(box, "clicked");
                }
            });
        }
        if (!box.dataset.click) {
            return done;
        }
        const follow = event => {
            if (event.target.closest("a, button, input, label, iframe")) {
                return;
            }
            closed(box);
            const link = box.dataset.click + (drawing ? "?again=true" : ""); // A preview is followed, not counted.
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
        return done;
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

    // The open layers, each where it belongs on the screen as it is now.
    const layers = [];

    function arrange() {
        let step = 0;
        for (const dialog of layers.filter(one => one.open)) {
            place(dialog, placed(dialog) ? 0 : step++);
        }
    }

    function openLayer(dialog) {
        const done = wire(dialog, () => dialog.close(), false);
        dialog.addEventListener("keydown", event => {
            if (event.key === "Escape") {
                done();
            }
        });
        layers.push(dialog);
        if (drawing) {
            dialog.open = true; // show() would move the focus.
            arrange();
        } else {
            dialog.show();
            arrange();
            dialog.querySelector(".popup-close").focus({ preventScroll: true });
        }
        report(dialog, "seen");
    }

    // A phone turned or a window made smaller must not leave 닫기 outside the screen. The address bar of a phone that
    // comes and goes while scrolling changes the height only: the layers stay where they are then, if they still fit.
    let width = window.innerWidth;
    window.addEventListener("resize", () => {
        const fit = layers.every(dialog => dialog.getBoundingClientRect().bottom <= window.innerHeight);
        if (!narrow.matches || width !== window.innerWidth || !fit) {
            width = window.innerWidth;
            arrange();
        }
    });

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
    const bars = [...document.querySelectorAll("div.site-popup-top")].filter(bar => !staysAway(bar));
    for (const bar of bars.reverse()) {
        page.prepend(bar);
        drawPicture(bar, 1);
        wire(bar, () => bar.remove(), false);
        bar.classList.remove("hidden");
        report(bar, "seen");
    }

    // The first popup of the administrator's list opens last, on top of the others.
    let layer = LOWEST;
    const filledIn = document.querySelector("main[data-no-popups]");
    for (const dialog of filledIn ? [] : [...document.querySelectorAll("dialog.site-popup")].reverse()) {
        if (staysAway(dialog)) {
            continue;
        }
        if (dialog.dataset.type === "WINDOW" && openWindow(dialog)) {
            continue;
        }
        dialog.style.zIndex = String(layer++);
        openLayer(dialog);
    }
})();
