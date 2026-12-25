"use strict";

// "공지 숨기기", the megaphone in the head of a board's list on a phone (board/list-box): pressed, the notices of that list are
// hidden, until it is pressed again. Only this browser keeps which ones (the site keeps nothing), by post and for all boards: a
// site-wide notice hidden once is hidden everywhere, and a notice that is new shows, with the megaphone off. A wide screen
// always shows them. Runs where it stands, before the browser has read the list, so that hidden notices are never seen.
(() => {
    const KEY = "javaboard-hidden-notices";  // localStorage: the hidden posts, the last hidden first
    const MOST = 200;
    const list = document.currentScript.closest(".board-list-box");
    const button = list.querySelector(".notice-toggle");
    const narrow = window.matchMedia("(max-width: 1023px)");
    let hidden = kept();

    function kept() {
        try {
            const posts = JSON.parse(localStorage.getItem(KEY));
            return Array.isArray(posts) ? posts : [];
        } catch {
            return [];  // No storage in this browser, or not what this script wrote.
        }
    }

    const notices = () => [...list.querySelectorAll(".notice-row")];
    const postOf = row => Number(row.id.replace(/^\D+/, ""));

    /** The megaphone is on when every notice here is hidden. A list of nothing but hidden notices (gallery) goes with them. */
    function show() {
        const rows = notices();
        for (const row of rows) {
            row.hidden = narrow.matches && hidden.includes(postOf(row));
        }
        for (const rowList of new Set(rows.map(row => row.parentElement))) {
            rowList.hidden = [...rowList.children].every(row => row.hidden);
        }
        button.setAttribute("aria-pressed", String(rows.length > 0 && rows.every(row => hidden.includes(postOf(row)))));
    }

    function readAgain() {
        hidden = kept();
        show();
    }

    button.addEventListener("click", () => {
        const here = notices().map(postOf);
        const others = hidden.filter(post => !here.includes(post));
        hidden = button.getAttribute("aria-pressed") === "true" ? others : [...here, ...others].slice(0, MOST);
        try {
            localStorage.setItem(KEY, JSON.stringify(hidden));
        } catch {
            // No storage: hidden on this page only.
        }
        show();
        list.dispatchEvent(new CustomEvent("javaboard:rows", {bubbles: true}));
    });

    button.hidden = false;
    const reading = new MutationObserver(show);
    reading.observe(list, {childList: true, subtree: true});
    document.addEventListener("DOMContentLoaded", () => {
        reading.disconnect();
        show();
    });
    narrow.addEventListener("change", show);
    // A list gone back to as it was, or left open while notices are hidden in another tab.
    window.addEventListener("pageshow", event => event.persisted && readAgain());
    window.addEventListener("storage", event => event.key === KEY && readAgain());
})();
