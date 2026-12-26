"use strict";

// The home page beside the banner group form, laid out for choosing a place between its boxes: every gap between two rows
// holds three places (left half, wide, right half); a pressed one becomes the group's own, and pressing one of its own
// takes it off (it stays marked until saved, so it can be pressed again). The rows are the site
// setting home.rows (HomeBannerPlaces gives the page laid out now in that form); the boxes are those the server drew. On a
// wide screen half boxes stack under each other as on the site around the group's own half banners, with a place for
// another half between them.
// homePlaces.start(layout, code) returns what place-map.js asks its owner for, arrange(document, device), press(target)
// and has(place), with count() (its places now), added(place) (one not saved yet), all(on) (its saved places kept or all
// taken off), value() (what changed, for the save request, or null) and clear() (back to what is saved).
(() => {
    const SIDES = { LEFT: "왼쪽 반 칸", WIDE: "긴 배너", RIGHT: "오른쪽 반 칸" };
    const COLUMNS = "grid grid-cols-1 gap-4";

    function row(line, at) {
        const halves = line.split("|").map(half => half.trim());
        const boxes = halves.map(half => half ? [half.split(/\s+/)[0]] : []);
        return { at, wide: halves.length === 1, left: boxes[0], right: boxes[1] ?? [] };
    }

    function start(layout, code) {
        const rows = layout.split("\n").filter(Boolean).map(row);
        const pages = new WeakMap(); // A page's boxes by their code in the setting, in the order it shows them.
        let added = []; // Pressed gaps: { row, side }, the row they come before.
        let removed = []; // Its places in the layout that were pressed: { row, side }.
        const same = (one, other) => one.row === other.row && one.side === other.side;
        const own = () => `banner:${code()}`;
        const saved = () => rows.flatMap(({ at, wide, left, right }) => [[left, wide ? "WIDE" : "LEFT"], [right, "RIGHT"]]
            .filter(([box]) => box.includes(own())).map(([, side]) => ({ row: at, side })));
        const at = place => ({ row: Number(place.dataset.row), side: place.dataset.side });
        const kept = () => saved().filter(place => !removed.some(one => same(one, place)));

        function boxesOf(document) {
            const boxes = new Map();
            const found = [["recent", "#recent-posts"], ["popular", "#popular-posts"], [null, ".board-widget[data-board]"],
                [null, ".site-slot[data-group]"]];
            for (const [name, selector] of found) {
                for (const box of document.querySelectorAll(`#content ${selector}`)) {
                    const key = name ?? box.dataset.board ?? `banner:${box.dataset.group}`;
                    boxes.set(key, [...boxes.get(key) ?? [], box]);
                }
            }
            return boxes;
        }

        // The page's boxes move into one part of their own, so they can be laid out again and again.
        function open(document) {
            const boxes = boxesOf(document);
            const old = [...document.querySelectorAll("#home-columns, #content > #recent-posts, #content > .board-group")];
            const part = document.createElement("div");
            part.className = "space-y-4";
            old.length ? old[0].before(part) : document.querySelector("#content")?.append(part);
            old.forEach(one => one.remove());
            return { part, boxes };
        }

        function element(document, className, ...children) {
            const made = document.createElement("div");
            made.className = className;
            made.append(...children);
            return made;
        }

        function gapFor(document, row, side) {
            const place = element(document, "place-gap", SIDES[side]);
            Object.assign(place.dataset, { row, side });
            return place;
        }

        const gap = (document, row) => element(document, "place-gaps", ...Object.keys(SIDES).map(side => gapFor(document, row, side)));

        // The rows this page shows, with the group's own places also where gaps were pressed.
        function shown(document, boxes) {
            const rest = new Map([...boxes].map(([key, all]) => [key, [...all]]));
            const mark = (place, row, side) => Object.assign(place.dataset, { slot: "HOME_COLUMN", group: code(), row, side });
            const half = (box, row, side) => box.map(key => {
                const one = rest.get(key)?.shift();
                if (one && key === own()) {
                    mark(one, row, side);
                }
                return one;
            }).filter(Boolean);
            const drawn = [];
            for (const { at: row, wide, left, right } of [...rows, { at: rows.length, left: [], right: [] }]) {
                for (const { side } of added.filter(place => place.row === row)) {
                    const place = element(document, "site-slot");
                    mark(place, row, side);
                    drawn.push({ at: row, own: true, wide: side === "WIDE", left: side === "RIGHT" ? [] : [place], right: side === "RIGHT" ? [place] : [] });
                }
                drawn.push({ at: row, wide, own: [...left, ...right].includes(own()), left: half(left, row, wide ? "WIDE" : "LEFT"), right: half(right, row, "RIGHT") });
            }
            return drawn.filter(one => one.left.length + one.right.length);
        }

        // Half rows around the group's own half rows share their columns, each column with places between its boxes.
        function stacked(document, drawn) {
            const parts = [];
            for (let from = 0; from < drawn.length;) {
                let to = from + 1;
                while (!drawn[from].wide && to < drawn.length && !drawn[to].wide) {
                    to++;
                }
                const run = drawn.slice(from, to);
                if (run.length > 1 && run.some(one => one.own)) {
                    const column = (half, side) => run.flatMap((one, index) => index && one[half].length && !one.own && !run[index - 1].own
                        ? [gapFor(document, one.at, side), ...one[half]] : one[half]);
                    parts.push({ at: run[0].at, ownFirst: run[0].own, own: run.at(-1).own, left: column("left", "LEFT"), right: column("right", "RIGHT") });
                } else {
                    parts.push(...run);
                }
                from = to;
            }
            return parts;
        }

        function arrange(document, device) {
            if (!pages.has(document)) {
                pages.set(document, open(document));
            }
            const { part, boxes } = pages.get(document);
            let drawn = shown(document, boxes);
            if (device === "pc") {
                drawn = stacked(document, drawn);
            }
            const parts = [];
            drawn.forEach((one, index) => {
                if (!(one.ownFirst ?? one.own) && !drawn[index - 1]?.own) {
                    parts.push(gap(document, one.at));
                }
                parts.push(one.wide ? element(document, `${COLUMNS} home-wide`, ...one.left)
                    : element(document, `${COLUMNS} md:grid-cols-2`, element(document, "min-w-0 space-y-4", ...one.left),
                        element(document, "min-w-0 space-y-4", ...one.right)));
            });
            if (!drawn.at(-1)?.own) {
                parts.push(gap(document, rows.length));
            }
            part.replaceChildren(...parts);
        }

        // A gap next to a saved place is never offered, so a row and side name one of the two.
        const isAdded = place => added.some(one => same(one, at(place))) && !saved().some(one => same(one, at(place)));

        return {
            arrange,
            press(target) {
                const place = target.closest(".place-gap, .site-slot[data-row]");
                if (!place) {
                    return false;
                }
                if (!pages.has(place.ownerDocument)) {
                    return true; // Laid out before the group was saved; the page as it is now is on its way.
                }
                const pressed = at(place);
                const without = list => list.filter(one => !same(one, pressed));
                if (place.matches(".place-gap")) {
                    added.push(pressed);
                } else if (isAdded(place)) {
                    added = without(added);
                } else {
                    removed = removed.some(one => same(one, pressed)) ? without(removed) : [...removed, pressed];
                }
                return true;
            },
            has: place => isAdded(place) || kept().some(one => same(one, at(place))),
            added: isAdded,
            count: () => kept().length + added.length,
            all(on) {
                added = [];
                removed = on ? [] : saved();
            },
            value: () => added.length + removed.length ? { layout, added, removed } : null,
            clear() {
                added = [];
                removed = [];
            }
        };
    }

    window.homePlaces = { start };
})();
