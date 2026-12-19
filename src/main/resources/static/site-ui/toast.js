"use strict";

// A toast: a short note at the bottom of the screen that goes away by itself (user request 2026-12-19: copied, saved
// and the like are shown this way, not left as text on the page). window.javaboardToast(message) shows one; a newer one
// replaces it. A page element with data-toast (a server's "저장했습니다." and the like) becomes a toast when the page
// loads and is hidden; without scripts it simply stays on the page. Errors stay on the page, never as toasts.
(() => {
    const SHOWN_MS = 2500;
    const FADE_MS = 300;
    let box = null;
    let timer = 0;

    function toast(message) {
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
        timer = setTimeout(() => {
            box.dataset.leaving = "true";
            timer = setTimeout(() => {
                box.hidden = true;
            }, FADE_MS);
        }, SHOWN_MS);
    }

    window.javaboardToast = toast;

    function start() {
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
