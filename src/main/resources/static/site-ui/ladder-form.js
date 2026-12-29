"use strict";

// A ladder in words (board/giveaway.html, and its line on the post form, post-part.js): what is written, one a line, and how
// many of its places are left and get 꽝, as the server fills them (service/giveaway/GiveawayService).
// window.javaboardLadder.words(results, entrants) is that sentence's part, start(root) keeps the sentence of the form in root
// (form-window.js puts it on the page).
window.javaboardLadder = (() => {
    const lines = results => results.split("\n").map(line => line.trim()).filter(Boolean);

    function words(results, entrants) {
        const written = lines(results);
        const left = entrants - written.length;
        return [...written, ...(left > 0 ? [`꽝 ${left}개`] : [])].join(", ");
    }

    function start(root) {
        const says = root.querySelector(".ladder-says");
        if (!says) {
            return; // A giveaway's.
        }
        const form = says.closest("form");
        const [entrants, results] = ["winners", "ladderResults"].map(name => form.querySelector(`[name=${name}]`));
        function say() {
            const count = lines(results.value).length;
            const places = Number(entrants.value);
            const tooMany = places > 0 && count > places;
            says.hidden = count === 0 || !places;
            says.classList.toggle("is-wrong", tooMany);
            says.textContent = tooMany ? `결과가 ${count}개로 참가 인원 ${places}명보다 많습니다.`
                : `${places}명이 나눠 갖는 결과: ${words(results.value, places)}`;
        }
        form.addEventListener("input", say);
        say();
    }

    start(document);
    return { words, start };
})();
