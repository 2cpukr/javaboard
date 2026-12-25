"use strict";

// What this browser did today, for counts that are "once a day per browser" (popup.js, slots.js), and other notes that
// end with a day. A note is a localStorage entry under "javaboard.popup." or "javaboard.slot." holding the time it ends;
// the server is told nothing about who reported.
(() => {
    const OURS = ["javaboard.popup.", "javaboard.slot."];

    function kept(name) {
        try {
            return Number(localStorage.getItem(name) || 0) > Date.now();
        } catch {
            return false;
        }
    }

    // Kept until the end of the day after days - 1 more days (1: midnight today), in the visitor's own clock.
    function keep(name, days) {
        const until = new Date();
        until.setHours(24, 0, 0, 0);
        until.setDate(until.getDate() + days - 1);
        try {
            for (let i = localStorage.length - 1; i >= 0; i--) {
                const old = localStorage.key(i);
                if (OURS.some(ours => old?.startsWith(ours)) && Number(localStorage.getItem(old)) <= Date.now()) {
                    localStorage.removeItem(old);
                }
            }
            localStorage.setItem(name, String(until.getTime()));
        } catch {
            // Storage is off: it happens, and counts, again next time.
        }
    }

    // Whether this is the first time today, remembered from now on.
    function first(name) {
        if (kept(name)) {
            return false;
        }
        keep(name, 1);
        return true;
    }

    window.javaboardToday = { kept, keep, first };
})();
