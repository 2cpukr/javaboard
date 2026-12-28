"use strict";

// The bar at the bottom of a phone and an upright tablet (fragments/phone-bar.html) goes while the reader reads on and
// comes back as soon as they pull the page up a little (user decision 2026-12-28), so a browser with a bar of its own
// there leaves the page its room; the top of a list or a post (fragments/phone-top.html) goes with it. Without this script it is always there; how it goes is site.css (is-away).
(() => {
    // The board the reader is on is in sight in the row of names, with a part of the one before it.
    const strip = document.getElementById("board-strip");
    const here = strip?.querySelector("[aria-current]");
    if (here) {
        strip.scrollLeft = here.offsetLeft - strip.offsetLeft - 72;
    }

    const bar = document.getElementById("phone-bar");
    if (!bar) {
        return;
    }
    /** A finger resting on the screen moves the page by less than this. */
    const PULL = 6;

    // Only the reader's own hand moves it: a page that goes to a comment by itself leaves it as it was.
    let byHand = false;
    for (const type of ["touchmove", "wheel"]) {
        window.addEventListener(type, () => { byHand = true; }, { passive: true });
    }
    for (const type of ["click", "keydown"]) {
        window.addEventListener(type, () => { byHand = false; }, { capture: true });
    }

    const pageHeight = () => document.documentElement.scrollHeight;
    // Without what an iPhone shows past either end of the page before it springs back.
    const place = () => Math.max(0, Math.min(window.scrollY, pageHeight() - window.innerHeight));
    let last = place();
    let height = pageHeight();
    // The scripts after this one fold and open parts of the page.
    window.addEventListener("load", () => { height = pageHeight(); });

    window.addEventListener("scroll", () => {
        const now = place();
        if (now === 0) {
            bar.classList.remove("is-away");
        } else if (height !== pageHeight()) {
            // A picture that came late pushed the page along, not the reader.
            height = pageHeight();
        } else if (Math.abs(now - last) < PULL) {
            return;
        } else if (byHand) {
            bar.classList.toggle("is-away", now > last);
        }
        last = now;
    }, { passive: true });

    // The open menu is a screen of its own (site-ui/common.js, which runs first): it is seen from its top, and closing it
    // goes back to where the reader was.
    const toggle = document.getElementById("board-menu-toggle");
    if (!toggle) {
        return;
    }
    const isOpen = () => toggle.getAttribute("aria-expanded") === "true";
    let left = 0;
    toggle.addEventListener("click", () => {
        if (!isOpen()) {
            left = window.scrollY;
        }
    }, { capture: true });
    toggle.addEventListener("click", () => {
        window.scrollTo({ top: isOpen() ? 0 : left, behavior: "instant" });
        last = place();
        height = pageHeight();
    });

    // 게시판 on a page without the menu (signing in, a message) leads here.
    if (location.hash === "#board-menu" && !toggle.hidden && getComputedStyle(bar).display !== "none") {
        history.replaceState(history.state, "", location.pathname + location.search);
        toggle.click();
    }
})();
