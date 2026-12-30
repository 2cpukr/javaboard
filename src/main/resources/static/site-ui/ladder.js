"use strict";

// A post's ladder (templates/fragments/giveaway.html, .giveaway-ladder). While it takes applications: the button says
// which start is chosen. Once drawn: puts the rungs the server drew (data-rungs "row:lane;…", lane = left of the rung)
// between the starts and the results and traces the viewer's way down, or everyone's one after another when the viewer
// has none. Pressing a name in the list traces that way. The results come from the server (the list); this only shows them.
(() => {
    const box = document.querySelector(".giveaway-ladder");
    if (!box) {
        return;
    }
    const button = document.querySelector("#giveaway-apply button");
    if (button) {
        const say = () => {
            const chosen = box.querySelector("input[name=lane]:checked");
            button.disabled = !chosen;
            button.classList.toggle("opacity-60", !chosen);
            button.textContent = chosen ? `${Number(chosen.value) + 1}번으로 신청` : "자리를 고르세요";
        };
        box.addEventListener("change", say);
        // The browser puts the choice back when the page is come back to.
        window.addEventListener("pageshow", say);
        say();
    }
    if (box.dataset.rungs === undefined) {
        return;
    }

    const lines = box.querySelector(".ladder-lines");
    const lanes = Number(box.dataset.lanes);
    const rows = Number(box.dataset.rows);
    const rungs = box.dataset.rungs.split(";").filter(Boolean).map(pair => pair.split(":").map(Number));
    const entries = [...box.querySelectorAll(".ladder-entry")];
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const SVG = "http://www.w3.org/2000/svg";
    const STEP = 20;
    const bottom = (rows + 1) * STEP;
    const colors = ["#4f46e5", "#e11d48", "#059669", "#d97706", "#0891b2", "#7c3aed", "#db2777", "#65a30d", "#ea580c", "#0284c7"];
    let width = 0;
    const x = lane => (lane + 0.5) * width / lanes;
    const y = row => (row + 1) * STEP;

    function node(name, attributes) {
        const element = document.createElementNS(SVG, name);
        for (const [key, value] of Object.entries(attributes)) {
            element.setAttribute(key, value);
        }
        return element;
    }

    const svg = node("svg", {height: bottom});
    lines.replaceChildren(svg);

    // The way down from a lane: straight down, across every rung met.
    function way(start) {
        const points = [[x(start), 0]];
        let at = start;
        for (let row = 0; row < rows; row++) {
            const right = rungs.some(([r, l]) => r === row && l === at);
            const left = rungs.some(([r, l]) => r === row && l === at - 1);
            if (right || left) {
                points.push([x(at), y(row)]);
                at += right ? 1 : -1;
                points.push([x(at), y(row)]);
            }
        }
        points.push([x(at), bottom]);
        return points;
    }

    const traced = new Set();
    function trace(lane, delay, still) {
        traced.add(lane);
        svg.querySelector(`[data-way="${lane}"]`)?.remove();
        const path = node("polyline", {points: way(lane).map(point => point.join(",")).join(" "), fill: "none", "data-way": lane,
            stroke: colors[lane % colors.length], "stroke-width": 4, "stroke-linejoin": "round", "stroke-linecap": "round"});
        svg.append(path);
        if (still || reduced) {
            return;
        }
        const length = path.getTotalLength();
        path.setAttribute("stroke-dasharray", length);
        path.animate([{strokeDashoffset: length}, {strokeDashoffset: 0}], {duration: 1600, delay, easing: "linear", fill: "backwards"});
    }

    // As wide as the starts above it; drawn again when that changes.
    function draw() {
        width = lines.clientWidth;
        svg.setAttribute("width", width);
        svg.replaceChildren();
        const line = {stroke: "currentColor", "stroke-width": 3, "stroke-linecap": "round"};
        for (let lane = 0; lane < lanes; lane++) {
            svg.append(node("line", {x1: x(lane), y1: 0, x2: x(lane), y2: bottom, ...line}));
        }
        for (const [row, lane] of rungs) {
            svg.append(node("line", {x1: x(lane), y1: y(row), x2: x(lane + 1), y2: y(row), ...line}));
        }
        traced.forEach(lane => trace(lane, 0, true));
    }

    draw();
    new ResizeObserver(() => {
        if (lines.clientWidth !== width) {
            draw();
        }
    }).observe(lines);

    const mine = entries.filter(entry => entry.hasAttribute("data-mine"));
    (mine.length ? mine : entries).forEach((entry, index) => trace(Number(entry.dataset.lane), index * 900));
    entries.forEach(entry => {
        entry.classList.add("cursor-pointer");
        entry.addEventListener("click", () => trace(Number(entry.dataset.lane), 0));
    });
})();
