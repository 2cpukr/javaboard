"use strict";

// A list search folded behind the magnifier of the list's head row (fragments/search-fold.html): it opens in the
// magnifier's place, a part of the row or the whole row on a phone (site.css). Escape or its ✕ closes it.
const searchOpen = document.querySelector(".search-open");
if (searchOpen) {
    const fold = document.querySelector("#search-fold");
    const words = fold.querySelector("input[type=search]");
    const showSearch = open => {
        fold.hidden = !open;
        searchOpen.hidden = open;
        searchOpen.setAttribute("aria-expanded", String(open));
        if (open) {
            words.focus();
            words.select();
        } else {
            searchOpen.focus();
        }
    };
    searchOpen.addEventListener("click", () => showSearch(true));
    fold.querySelector(".search-close").addEventListener("click", () => showSearch(false));
    // 검색 at the top of a phone's list (fragments/phone-top) opens and closes the board's own, at the head of the list.
    document.querySelector(".top-search")?.addEventListener("click", event => {
        event.preventDefault();
        window.scrollTo({top: 0, behavior: "instant"});
        showSearch(fold.hidden);
    });
    fold.addEventListener("keydown", event => {
        if (event.key === "Escape") {
            event.preventDefault();
            showSearch(false);
        }
    });
}
