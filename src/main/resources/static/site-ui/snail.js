"use strict";

// The snail race page (templates/games/snail.html). After a bet the track carries the finishing order the server drew
// (data-order, winner first): each snail crawls to the finish line at an uneven pace, the winner first, then every
// lane shows its place and the result appears. A narrow screen runs them longer and more evenly: on its short lane a
// sprint looks like a jump. With reduced motion the snails jump straight to the line. Then a snail
// is picked at random for the next race, unless the member picked one while they ran.
// A points button fills the box, and the button of the points in the box is the pressed one.
(() => {
    const box = document.getElementById("bet");
    const buttons = document.querySelectorAll(".snail-bet");
    const mark = () => buttons.forEach(button =>
        button.setAttribute("aria-pressed", String(Number(box.value) === Number(button.dataset.bet))));
    buttons.forEach(button => button.addEventListener("click", () => {
        box.value = button.dataset.bet;
        mark();
    }));
    if (box) {
        box.addEventListener("input", mark);
        // The browser may put back what was in the box on the way back to the page.
        window.addEventListener("pageshow", mark);
    }
})();

(() => {
    const track = document.getElementById("snail-track");
    const order = track?.dataset.order?.split(",").map(Number);
    if (!order || order.length === 0) {
        return;
    }
    const result = document.getElementById("snail-result");
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const narrow = window.matchMedia("(max-width: 1023px)").matches;

    const picks = document.querySelectorAll(".snail-pick input");
    let picked = false;
    picks.forEach(pick => pick.addEventListener("change", () => {
        picked = true;
    }));

    // Progress points (0..1) that only go forward, at uneven steps, ending at the line.
    function pace(steps) {
        const points = [0];
        let left = 1;
        for (let i = 1; i < steps; i++) {
            const step = left * (narrow
                ? (0.6 + Math.random() * 0.8) / (steps - i + 1)
                : 0.15 + Math.random() * 0.35);
            points.push(points[i - 1] + step);
            left -= step;
        }
        points.push(1);
        return points;
    }

    function finish() {
        for (const place of track.querySelectorAll(".snail-place")) {
            place.classList.remove("invisible");
        }
        if (result) {
            result.hidden = false;
        }
        if (!picked && picks.length > 0) {
            picks[Math.floor(Math.random() * picks.length)].checked = true;
        }
    }

    const runs = [];
    order.forEach((number, index) => {
        const lane = track.querySelector(`.snail-lane[data-snail="${number}"]`);
        const runner = lane?.querySelector(".snail-runner");
        const path = lane?.querySelector(".snail-path");
        if (!runner || !path) {
            return;
        }
        const distance = Math.max(0, path.clientWidth - runner.offsetWidth - 4);
        if (reduced) {
            runner.style.transform = `translateX(${distance}px)`;
            return;
        }
        // Later places take longer, by more than the random spread, so the order holds.
        const duration = narrow
            ? 5000 + index * 750 + Math.random() * 500
            : 3000 + index * 450 + Math.random() * 300;
        const frames = pace(6).map(progress => ({transform: `translateX(${Math.round(progress * distance)}px)`}));
        runs.push(runner.animate(frames, {duration, easing: "linear", fill: "forwards"}).finished);
    });
    Promise.all(runs).then(finish, finish);
})();
