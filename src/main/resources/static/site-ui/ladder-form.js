"use strict";

// The form of a giveaway or a ladder (board/giveaway.html), whose tabs are its methods, and a ladder in words for its line on
// the post form too (post-part.js): what is written, one a line, and how many of its places are left and get 꽝, as the server
// fills them (service/giveaway/GiveawayService). window.javaboardLadder.words(results, entrants) is that part of the sentence,
// start(root) starts the form in root (form-window.js puts it on the page), and choose(form, method) turns to a method's tab,
// unless it is null, or a giveaway's while one is shown.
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
            return;
        }
        const form = says.closest("form");
        const [entrants, results, cost] = ["winners", "ladderResults", "costPoints"].map(name => form.querySelector(`[name=${name}]`));
        const isLadder = () => form.elements.method.value === "LADDER";
        let ladder = isLadder();
        // How many it is for the kind not shown: a ladder begins with more than one.
        let others = ladder ? "1" : form.querySelector("[data-lanes]").dataset.lanes;
        function say() {
            if (isLadder() !== ladder) {
                ladder = !ladder;
                [entrants.value, others] = [others, entrants.value];
            }
            // Kept for coming back to the tab, but not sent with the other's.
            results.disabled = !ladder;
            if (cost) {
                cost.disabled = ladder;
            }
            const count = lines(results.value).length;
            const places = Number(entrants.value);
            const tooMany = places > 0 && count > places;
            says.hidden = count === 0 || !places;
            says.classList.toggle("is-wrong", tooMany);
            says.textContent = tooMany ? `결과가 ${count}개로 인원 ${places}명보다 많습니다.`
                : `${places}명이 나눠 갖는 결과: ${words(results.value, places)}`;
        }
        form.addEventListener("input", say);
        say();
    }

    function choose(form, method) {
        const shown = form.elements.method.value;
        if (!method || (method === "LADDER") === (shown === "LADDER")) {
            return;
        }
        const tab = form.querySelector(`[name=method][value=${method}]`);
        tab.checked = true;
        tab.dispatchEvent(new Event("input", {bubbles: true}));
    }

    start(document);
    return { words, start, choose };
})();
