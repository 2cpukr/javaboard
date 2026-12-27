"use strict";

// On a phone and an upright tablet the header (fragments/header.html: the logo, 쪽지, 알림, 메뉴) comes back wherever the
// reader is as soon as they pull the page up a little, and goes when they read on (user decision 2026-12-27). It stands
// where it stood in the page otherwise, and always without this script; how it stands over the page is site.css (is-back).
(() => {
    const header = document.getElementById("site-header");
    if (!header) {
        return;
    }
    /** A finger resting on the screen moves the page by less than this. */
    const PULL = 6;

    // Only the reader's own hand brings it back: a page that goes to a comment or to its top by itself would be covered.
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

    window.addEventListener("scroll", () => {
        const now = place();
        if (now === 0) {
            header.classList.remove("is-back");
        } else if (height !== pageHeight()) {
            // A picture that came late pushed the page along, not the reader.
            height = pageHeight();
        } else if (Math.abs(now - last) < PULL) {
            return;
        } else {
            header.classList.toggle("is-back", byHand && now < last);
        }
        last = now;
    }, { passive: true });

    // The open menu is a screen of its own (site-ui/common.js, which runs first): it is seen from its top, and closing it
    // goes back to where the reader was.
    const toggle = document.getElementById("board-menu-toggle");
    let left = 0;
    toggle?.addEventListener("click", () => {
        if (toggle.getAttribute("aria-expanded") !== "true") {
            left = window.scrollY;
        }
    }, { capture: true });
    toggle?.addEventListener("click", () => {
        const open = toggle.getAttribute("aria-expanded") === "true";
        window.scrollTo({ top: open ? 0 : left, behavior: "instant" });
        header.classList.toggle("is-back", !open && window.scrollY > 0);
        last = place();
        height = pageHeight();
    });
})();
