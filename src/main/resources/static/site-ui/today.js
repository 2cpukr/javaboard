"use strict";

// What this browser did today, and other notes that end with a day or after some minutes (popup.js, slots.js). A note is a localStorage entry
// under "javaboard.popup." or "javaboard.slot." holding the time it ends. The server counts "once a day per browser" by
// itself, by a random mark it gives the browser for the day; the notes only save it reports it would not count.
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
        write(name, until.getTime());
    }

    const keepFor = (name, minutes) => write(name, Date.now() + minutes * 60_000);

    function write(name, until) {
        try {
            for (let i = localStorage.length - 1; i >= 0; i--) {
                const old = localStorage.key(i);
                if (OURS.some(ours => old?.startsWith(ours)) && Number(localStorage.getItem(old)) <= Date.now()) {
                    localStorage.removeItem(old);
                }
            }
            localStorage.setItem(name, String(until));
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

    // Reports to the server, also while the page is being left. 202: this browser had no mark for today and has one
    // now, so it reports once more to be counted.
    function tell(address) {
        const send = () => fetch(address, { method: "POST", keepalive: true });
        send().then(answer => answer.status === 202 ? send() : null).catch(() => {});
    }

    window.javaboardToday = { kept, keep, keepFor, first, tell };
})();
