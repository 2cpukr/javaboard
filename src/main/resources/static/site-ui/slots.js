"use strict";

// The slots drawn by fragments/banner (named without "banner"/"ad" so filter lists skip it). Once a page has loaded,
// and again when its width changes, each item that takes up room on the screen (data-item: which one and where) is
// reported to the slot's data-seen address, once a day per browser in each place (today.js). One request tells of all of them: that is when an impression counts,
// so an item the page hides for the screen's width is not counted. Clicks are counted by the server (/go/).
// Each AdSense unit that shows is filled once: loads Google's ad script once (pages that may show ads allow it in their
// Content-Security-Policy) and asks it to fill the unit. A hidden unit is left alone (Google cannot size it), and
// filled if a wider window shows it later. Does nothing on pages without slots.
// A unit the visitor's ad blocker blocks is not counted. Its place shows the slot's own image banner (the <template>
// after it), or else one line that asks to allow the site (data-note, once on the page) with a link to how (slot-help.js).
// Nothing here gets AdSense past a blocker, and a unit Google left empty or has not answered for yet stays as it is.
(() => {
    if (!document.querySelector(".site-slot")) {
        return;
    }
    const COUNTED = "javaboard.slot.counted.";
    const reported = new Set();

    // Takes up room: not hidden by display:none (itself or a parent) and wider than nothing.
    const shows = (item) => item.offsetWidth > 0 && item.getClientRects().length > 0;

    // Google's ad script: undefined until it has answered, then whether it came.
    let scriptCame;

    /** What some blockers put in place of Google's script leaves a frame of no size right in the unit; Google's is in a box. */
    const imitated = (unit) => [...unit.children].some(child => child.matches("iframe[id^='aswift_']") && child.offsetWidth <= 1);
    const answered = (unit) => !imitated(unit) && (unit.dataset.adStatus || unit.querySelector(":scope > div[id^='aswift_']"));
    const hiddenAlone = (unit) => getComputedStyle(unit).display === "none" && unit.parentElement.getClientRects().length > 0;
    /** Google itself may hide only a unit it left empty. */
    const blocked = (unit) => hiddenAlone(unit) ? !unit.dataset.adStatus?.startsWith("unfill")
        : shows(unit) && !answered(unit) && (scriptCame === false || imitated(unit));

    function replaceBlocked() {
        for (const unit of document.querySelectorAll("ins.adsbygoogle[data-ad-client]:not([data-replaced])")) {
            if (!blocked(unit)) {
                continue;
            }
            unit.dataset.replaced = "";
            const own = unit.nextElementSibling;
            if (own?.matches("template")) {
                own.replaceWith(own.content.cloneNode(true));
            } else if (unit.dataset.note && !document.querySelector(".slot-note")) {
                unit.after(note(unit.dataset));
            }
        }
    }

    /** The line, each sentence kept together, the link after the last one. */
    function note({note: text, help}) {
        const line = document.createElement("p");
        line.className = "slot-note";
        for (const sentence of text.replace(/([.!?])\s+/g, "$1\n").split("\n")) {
            const part = document.createElement("span");
            part.textContent = `${sentence} `;
            line.append(part);
        }
        const how = document.createElement("button");
        how.type = "button";
        how.textContent = "해제 방법";
        how.setAttribute("aria-haspopup", "dialog");
        how.addEventListener("click", async () => (await import(help)).open(how));
        line.lastElementChild.append(how);
        return line;
    }

    /** An AdSense unit counts once Google's script has come for it. */
    const counts = (item) => !item.matches("ins") || scriptCame && !("replaced" in item.dataset);

    function report() {
        const seen = [];
        for (const item of document.querySelectorAll(".site-slot .slot-item[data-item]")) {
            if (!reported.has(item) && counts(item) && shows(item)) {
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
        const units = [...document.querySelectorAll("ins.adsbygoogle[data-ad-client]:not([data-unit-ready], [data-replaced])")]
            .filter(shows);
        if (!units.length || scriptCame === false) {
            return;
        }
        if (!document.querySelector("script[data-adsense-loader]")) {
            const loader = document.createElement("script");
            loader.async = true;
            loader.crossOrigin = "anonymous";
            loader.dataset.adsenseLoader = "";
            loader.src = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client="
                + encodeURIComponent(units[0].dataset.adClient);
            for (const [answer, came] of [["load", true], ["error", false]]) {
                loader.addEventListener(answer, () => {
                    scriptCame = came;
                    // What the script does to the units comes first.
                    setTimeout(look, 50);
                });
            }
            document.head.append(loader);
        }
        for (const unit of units) {
            unit.dataset.unitReady = "";
            (window.adsbygoogle = window.adsbygoogle || []).push({});
        }
    }

    function look() {
        replaceBlocked();
        report();
        fill();
    }

    let waiting;
    window.addEventListener("resize", () => {
        clearTimeout(waiting);
        waiting = setTimeout(look, 300);
    });
    look();
    if (document.querySelector("ins.adsbygoogle")) {
        // Some blockers hide a unit only a moment after the page is drawn.
        setTimeout(look, 1500);
    }
})();
