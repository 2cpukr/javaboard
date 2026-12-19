"use strict";

// A drawn ladder on a post (templates/fragments/giveaway.html, .giveaway-ladder): draws the lanes, the rungs the server
// drew (data-rungs "row:lane;…", lane = left of the rung) and each entrant's name on top and the results below (.ladder-result-names), then
// traces every entrant's way down one after another. Pressing a name in the list traces that way again. The results
// themselves come from the server (the list under the ladder); this only shows them.
(() => {
    const box = document.querySelector(".giveaway-ladder");
    const board = box?.querySelector(".ladder-board");
    if (!box || !board) {
        return;
    }
    const lanes = Number(box.dataset.lanes);
    const rows = Number(box.dataset.rows);
    const rungs = (box.dataset.rungs || "").split(";").filter(Boolean).map(pair => pair.split(":").map(Number));
    const entries = [...box.querySelectorAll(".ladder-entry")];
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const SVG = "http://www.w3.org/2000/svg";
    const GAP = 64, STEP = 22, TOP = 30, SIDE = 32;
    const bottom = TOP + (rows + 1) * STEP;
    const width = SIDE * 2 + (lanes - 1) * GAP;
    const height = bottom + 30;
    const colors = ["#4f46e5", "#e11d48", "#059669", "#d97706", "#0891b2", "#7c3aed", "#db2777", "#65a30d", "#ea580c", "#0284c7"];
    const x = lane => SIDE + lane * GAP;
    const y = row => TOP + (row + 1) * STEP;

    function node(name, attributes, text) {
        const element = document.createElementNS(SVG, name);
        for (const [key, value] of Object.entries(attributes)) {
            element.setAttribute(key, value);
        }
        if (text !== undefined) {
            element.textContent = text;
        }
        return element;
    }

    const svg = node("svg", {viewBox: `0 0 ${width} ${height}`, width, height, role: "img"});
    const names = new Map(entries.map(entry => [Number(entry.dataset.lane), entry.dataset.name]));
    const resultNames = [...box.querySelectorAll(".ladder-result-names li")].map(item => item.textContent);
    for (let lane = 0; lane < lanes; lane++) {
        svg.append(node("line", {x1: x(lane), y1: TOP, x2: x(lane), y2: bottom, stroke: "currentColor", "stroke-opacity": 0.25, "stroke-width": 3}));
        svg.append(node("text", {x: x(lane), y: TOP - 10, "text-anchor": "middle", "font-size": 12, fill: "currentColor", "fill-opacity": 0.8},
            short(names.get(lane) ?? "—")));
        svg.append(node("text", {x: x(lane), y: bottom + 20, "text-anchor": "middle", "font-size": 12, "font-weight": 600,
            fill: "currentColor"}, short(resultNames[lane] ?? "")));
    }
    for (const [row, lane] of rungs) {
        svg.append(node("line", {x1: x(lane), y1: y(row), x2: x(lane + 1), y2: y(row), stroke: "currentColor", "stroke-opacity": 0.25, "stroke-width": 3}));
    }
    board.append(svg);

    function short(text) {
        return text.length > 6 ? text.slice(0, 5) + "…" : text;
    }

    // The way down from a lane: straight down, across every rung met.
    function way(start) {
        const points = [[x(start), TOP]];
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

    const paths = new Map();
    function trace(lane, delay) {
        paths.get(lane)?.remove();
        const points = way(lane);
        const path = node("polyline", {points: points.map(point => point.join(",")).join(" "), fill: "none",
            stroke: colors[lane % colors.length], "stroke-width": 4, "stroke-linejoin": "round", "stroke-linecap": "round"});
        svg.append(path);
        paths.set(lane, path);
        if (reduced) {
            return;
        }
        const length = path.getTotalLength();
        path.setAttribute("stroke-dasharray", length);
        path.setAttribute("stroke-dashoffset", length);
        path.animate([{strokeDashoffset: length}, {strokeDashoffset: 0}],
            {duration: 1600, delay, easing: "linear", fill: "forwards"});
    }

    entries.forEach((entry, index) => {
        trace(Number(entry.dataset.lane), index * 900);
        entry.classList.add("cursor-pointer");
        entry.addEventListener("click", () => trace(Number(entry.dataset.lane), 0));
    });
})();
