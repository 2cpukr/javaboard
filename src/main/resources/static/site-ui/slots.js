"use strict";

// The slots drawn by fragments/banner (named without "banner"/"ad" so filter lists skip it). Once a page has loaded,
// and again when its width changes, each item that takes up room on the screen (data-item: which one and where) is
// reported to the slot's data-seen address, once a day per browser in each place (today.js). One request tells of all of them: that is when an impression counts,
// so an item the page hides for the screen's width is not counted. Clicks are counted by the server (/go/).
// Each AdSense unit that shows is filled once: loads Google's ad script once (pages that may show ads allow it in their
// Content-Security-Policy) and asks it to fill the unit. A hidden unit is left alone (Google cannot size it), and
// filled if a wider window shows it later. Does nothing on pages without slots.
(() => {
    if (!document.querySelector(".site-slot")) {
        return;
    }
    const COUNTED = "javaboard.slot.counted.";
    const reported = new Set();

    // Takes up room: not hidden by display:none (itself or a parent) and wider than nothing.
    const shows = (item) => item.offsetWidth > 0 && item.getClientRects().length > 0;

    function report() {
        const seen = [];
        for (const item of document.querySelectorAll(".site-slot .slot-item[data-item]")) {
            if (!reported.has(item) && shows(item)) {
                reported.add(item);
                if (window.javaboardToday.first(`${COUNTED}${item.dataset.item}.seen`)) {
                    seen.push(item.dataset.item);
                }
            }
        }
        const address = document.querySelector(".site-slot[data-seen]")?.dataset.seen;
        if (seen.length && address) {
            window.javaboardToday.tell(`${address}?i=${encodeURIComponent(seen.join(","))}`);
        }
    }

    function fill() {
        const units = [...document.querySelectorAll("ins.adsbygoogle[data-ad-client]:not([data-unit-ready])")]
            .filter(shows);
        if (!units.length) {
            return;
        }
        if (!document.querySelector("script[data-adsense-loader]")) {
            const loader = document.createElement("script");
            loader.async = true;
            loader.crossOrigin = "anonymous";
            loader.dataset.adsenseLoader = "";
            loader.src = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client="
                + encodeURIComponent(units[0].dataset.adClient);
            document.head.append(loader);
        }
        for (const unit of units) {
            unit.dataset.unitReady = "";
            (window.adsbygoogle = window.adsbygoogle || []).push({});
        }
    }

    function look() {
        report();
        fill();
    }

    let waiting;
    window.addEventListener("resize", () => {
        clearTimeout(waiting);
        waiting = setTimeout(look, 300);
    });
    look();
})();
