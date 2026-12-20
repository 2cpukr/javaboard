"use strict";

// A toast: a short note that goes away by itself (user request 2026-12-19: copied, saved and the like are shown this
// way, not left as text on the page). window.javaboardToast(message, near) shows one; a newer one replaces it. Given the
// element that was pressed (near), it shows right below that element (above it when there is no room below), otherwise
// at the bottom of the screen. A page element with data-toast (a server's "저장했습니다." and the like) becomes a toast when the page
// loads and is hidden; without scripts it simply stays on the page. Errors stay on the page, never as toasts. A button
// with data-toast-note="<text>" shows that text as a toast below it when pressed (e.g. a comment whose replies are full).
(() => {
    const SHOWN_MS = 2500;
    const FADE_MS = 300;
    let box = null;
    let timer = 0;

    // Below the pressed element, centred on it and kept inside the screen; above it when it would run off the bottom.
    function place(near) {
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
        const left = Math.min(Math.max(rect.left + rect.width / 2 - width / 2, GAP), window.innerWidth - width - GAP);
        const below = rect.bottom + GAP;
        const top = below + height + GAP > window.innerHeight ? Math.max(rect.top - height - GAP, GAP) : below;
        box.style.left = `${Math.max(left, GAP)}px`;
        box.style.top = `${top}px`;
    }

    function toast(message, near) {
        if (!message) {
            return;
        }
        if (!box) {
            box = document.createElement("div");
            box.className = "site-toast";
            box.setAttribute("role", "status");
            box.setAttribute("aria-live", "polite");
            document.body.append(box);
        }
        clearTimeout(timer);
        box.textContent = message;
        box.hidden = false;
        delete box.dataset.leaving;
        place(near);
        timer = setTimeout(() => {
            box.dataset.leaving = "true";
            timer = setTimeout(() => {
                box.hidden = true;
            }, FADE_MS);
        }, SHOWN_MS);
    }

    window.javaboardToast = toast;

    function start() {
        document.addEventListener("click", event => {
            const button = event.target.closest ? event.target.closest("button[data-toast-note]") : null;
            if (button) {
                toast(button.dataset.toastNote, button);
            }
        });
        const notes = [...document.querySelectorAll("[data-toast]")];
        const text = notes.map(note => note.textContent.replace(/\s+/g, " ").trim()).filter(Boolean).join(" ");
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
