"use strict";

// The site's real pages shown in an administrator's preview (popups-ui/popup-place.js, banners-ui/banner-places.js).
// sitePage.read(address, device) resolves to a copy of the page as a guest sees it, or null when the site does not show
// it (maintenance): without its scripts, dialogs and popups, so it reports no banner as seen, and asked for in a way the
// server counts no visit (service/visitor/PreviewRequest). device is "pc" or "phone": whose page the server draws.
// The pages are kept until sitePage.forget(). sitePage.html(page) is the page as text for a frame. sitePage.fit(screen,
// frame, size, room) scales a frame as wide and high as size to the box around screen, at most room high;
// sitePage.show(screen, html, { size, room, title, ready }) puts html on the screen in such a frame, in place of the
// one before once it is ready.
window.sitePage = (() => {
    const AROUND = 32;
    const pages = new Map();

    function fetched(address, device) {
        const key = `${device} ${address}`;
        if (!pages.has(key)) {
            pages.set(key, fetch(address, { credentials: "omit", cache: "no-store",
                headers: { Accept: "text/html", "X-Javaboard-Preview": device } })
                .then(response => response.ok ? response.text() : null)
                .then(html => {
                    const page = html && new DOMParser().parseFromString(html, "text/html");
                    if (!page?.querySelector("#site-header")) {
                        return null;
                    }
                    page.querySelectorAll("script, dialog, .site-popup, .site-popup-top, meta[http-equiv]").forEach(one => one.remove());
                    return page;
                })
                .catch(() => null));
        }
        return pages.get(key);
    }

    async function read(address, device = "pc") {
        return (await fetched(address, device))?.cloneNode(true) ?? null;
    }

    // Pages asked for from now on are read anew.
    const forget = () => pages.clear();

    const html = page => `<!doctype html>${page.documentElement.outerHTML}`;

    function fit(screen, frame, size, room) {
        const scale = Math.min(screen.parentElement.clientWidth - AROUND, room * size.width / size.height, size.width) / size.width;
        screen.style.width = `${size.width * scale}px`;
        screen.style.height = `${size.height * scale}px`;
        if (frame) {
            Object.assign(frame.style, { position: "absolute", top: "0", left: "0", border: "0",
                width: `${size.width}px`, height: `${size.height}px`,
                transform: `scale(${scale})`, transformOrigin: "0 0" });
        }
    }

    // The new drawing takes the old one's place once it is ready, so the box does not flicker while typing. The frame
    // may run scripts but not open windows or leave the page.
    function show(screen, text, { size, room, title, ready }) {
        const frame = document.createElement("iframe");
        frame.setAttribute("sandbox", "allow-scripts allow-same-origin");
        frame.title = title;
        frame.tabIndex = -1;
        fit(screen, frame, size, room);
        frame.style.visibility = "hidden";
        frame.addEventListener("load", () => {
            for (const older of [...screen.children].slice(0, [...screen.children].indexOf(frame))) {
                older.remove();
            }
            frame.style.visibility = "";
            ready(frame);
        });
        frame.srcdoc = text;
        screen.append(frame);
    }

    return { read, forget, html, fit, show };
})();
