"use strict";

// A toast: a short note that goes away by itself (user request 2026-12-19: copied, saved and the like are shown this
// way, not left as text on the page). window.javaboardToast(message, near, row) shows one; a newer one replaces it. A message
// of two parts, [why, from when], is a small box with the second on a line of its own. Given the
// element that was pressed (near), it shows right below that element (above it when there is no room below), otherwise
// at the bottom of the screen; over an open dialog it stands in that. It waits under the mouse; given what that element
// stands in as well (row), it starts no further left than that, where it fits. A page element with data-toast (a server's "저장했습니다." and the like) becomes a toast when the page
// loads and is hidden; without scripts it simply stays on the page. window.javaboardToastNext(message) keeps one for the
// page that is loaded next (a button sent in place, then the page again). Errors stay on the page; only why a pressed
// button did nothing is said this way, beside it (board.js, data-act).
// window.javaboardProgressToast(near) is the same box for work that takes a while (sending files): it stays, with a
// bar, until its close() — show(fraction, message) moves the bar (fraction 0..1, or null while the amount is unknown).
(() => {
    const SHOWN_MS = 2500;
    /** Two sentences (why, and from when) take longer to read than "저장했습니다.": more for each letter past the first ones. */
    const SHORT = 25;
    const LETTER_MS = 70;
    const FADE_MS = 300;
    let box = null;
    let timer = 0;
    /** Whether the note goes away by itself: not while files are on their way. */
    let leaves = false;

    // Below the element, centred on it; above it when it would run off the bottom. Always inside the screen, also when the
    // element is not (a photo on its way that was scrolled away).
    function place(near, row) {
        if (!near || !near.getBoundingClientRect) {
            delete box.dataset.anchored;
            box.style.left = "";
            box.style.top = "";
            return;
        }
        box.dataset.anchored = "true";
        const GAP = 8;
        const rect = near.getBoundingClientRect();
        const width = box.offsetWidth;
        const height = box.offsetHeight;
        const inside = (at, size, screen) => Math.max(Math.min(at, screen - size - GAP), GAP);
        const below = rect.bottom + GAP;
        const top = below + height + GAP > window.innerHeight ? rect.top - height - GAP : below;
        const left = Math.max(rect.left + rect.width / 2 - width / 2, row ? row.getBoundingClientRect().left : 0);
        box.style.left = `${inside(left, width, window.innerWidth)}px`;
        box.style.top = `${inside(top, height, window.innerHeight)}px`;
    }

    function leaveIn(ms) {
        clearTimeout(timer);
        timer = setTimeout(() => {
            box.dataset.leaving = "true";
            timer = setTimeout(() => {
                box.hidden = true;
            }, FADE_MS);
        }, ms);
    }

    function open(message, near, row) {
        if (!box) {
            box = document.createElement("div");
            box.className = "site-toast";
            box.setAttribute("role", "status");
            box.setAttribute("aria-live", "polite");
            box.addEventListener("mouseenter", () => {
                if (leaves) {
                    clearTimeout(timer);
                    delete box.dataset.leaving;
                }
            });
            box.addEventListener("mouseleave", () => {
                if (leaves) {
                    leaveIn(SHOWN_MS);
                }
            });
        }
        // Over an open dialog nothing outside of it can be seen.
        const over = near?.closest?.("dialog[open]") ?? [...document.querySelectorAll("dialog:modal")].at(-1) ?? document.body;
        if (box.parentElement !== over) {
            over.append(box);
        }
        clearTimeout(timer);
        leaves = false;
        // Why, and from when: a small box of a few lines instead of one long one (user request 2026-12-27).
        box.toggleAttribute("data-lines", Array.isArray(message));
        box.replaceChildren(...[message].flat().map((line, index) => {
            const part = document.createElement(index === 0 ? "span" : "b");
            // "10분에 1개까지" stays in one line.
            part.textContent = line.replace(/(\d\S*에) (?=\d)/g, "$1\u00a0");
            return part;
        }));
        box.hidden = false;
        delete box.dataset.leaving;
        place(near, row);
    }

    function toast(message, near, row) {
        if (!message) {
            return;
        }
        open(message, near, row);
        const letters = [message].flat().join(" ").length;
        leaves = true;
        leaveIn(SHOWN_MS + Math.max(letters - SHORT, 0) * LETTER_MS);
    }

    window.javaboardToast = toast;

    const NEXT = "javaboard-toast";
    window.javaboardToastNext = message => {
        try {
            sessionStorage.setItem(NEXT, message);
        } catch {
            // Storage refused (private mode): the page itself shows what changed.
        }
    };

    function kept() {
        try {
            const message = sessionStorage.getItem(NEXT);
            sessionStorage.removeItem(NEXT);
            return message;
        } catch {
            return null;
        }
    }

    window.javaboardProgressToast = near => {
        const bar = document.createElement("progress");
        bar.className = "site-toast-bar";
        bar.max = 1;
        let shown = false;
        return {
            show(fraction, message) {
                // Another toast took the box meanwhile: take it back, the work is still going on.
                if (!shown || !bar.isConnected) {
                    open(message, near);
                    box.append(bar);
                    shown = true;
                } else {
                    box.firstChild.textContent = message;
                }
                if (fraction === null) {
                    bar.removeAttribute("value");
                } else {
                    bar.value = fraction;
                }
                place(near);
            },
            close() {
                if (shown && bar.isConnected) {
                    box.hidden = true;
                }
                shown = false;
            }
        };
    };

    function start() {
        const notes = [...document.querySelectorAll("[data-toast]")];
        const text = [...notes.map(note => note.textContent.replace(/\s+/g, " ").trim()), kept()].filter(Boolean).join(" ");
        notes.forEach(note => {
            note.hidden = true;
        });
        toast(text);
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", start);
    } else {
        start();
    }
})();
