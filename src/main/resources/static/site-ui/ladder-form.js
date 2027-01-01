"use strict";

// The form of a giveaway or a ladder (board/giveaway.html), whose tabs are its methods, and a ladder in words for its line on
// the post form (post-part.js): what is written, one a line, and how many of its places are left and get 꽝, as the server
// fills them (service/giveaway/GiveawayService). window.javaboardLadder.words(results, entrants) is that part of the sentence,
// start(root) starts the form in root (form-window.js puts it on the page).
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
        const starts = box => box.closest(".giveaway-row").dataset;
        let others = ladder ? starts(entrants).first ?? "1" : starts(entrants).lanes;
        // A new one's first come and random start with their own numbers, until the writer changes one: then it stays.
        const starting = new Set([entrants, cost].filter(box => box && starts(box).first
            && (ladder || box.value === starts(box).first)));
        // Each method has its own explanation of a box: only the chosen one's is read with it.
        const notes = new Map([entrants, cost].filter(Boolean).map(box => [box, [...box.closest(".giveaway-row").querySelectorAll(".press-note")]]));
        function explain() {
            for (const [box, all] of notes) {
                const others = (box.getAttribute("aria-describedby") ?? "").split(" ").filter(id => id && !all.some(note => note.id === id));
                const shown = all.filter(note => getComputedStyle(note.parentElement).display !== "none").map(note => note.id);
                box.setAttribute("aria-describedby", [...shown, ...others].join(" "));
            }
        }
        function say() {
            explain();
            if (isLadder() !== ladder) {
                ladder = !ladder;
                [entrants.value, others] = [others, entrants.value];
            }
            if (!ladder) {
                starting.forEach(box => { box.value = form.elements.method.value === "RANDOM" ? starts(box).random : starts(box).first; });
            }
            // Kept for coming back to the tab, but not sent with the other's.
            results.disabled = !ladder;
            if (cost) {
                cost.disabled = ladder;
            }
            const count = lines(results.value).length;
            const places = Number(entrants.value);
            const tooMany = places > 0 && count > places;
            says.hidden = !tooMany;
            says.textContent = tooMany ? `결과가 ${count}개로 인원 ${places}명보다 많습니다.` : "";
        }
        form.addEventListener("input", event => {
            if (!(ladder && event.target === entrants)) {
                starting.delete(event.target);
            }
            say();
        });
        say();
    }

    start(document);
    return { words, start };
})();
