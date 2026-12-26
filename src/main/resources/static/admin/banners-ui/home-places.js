"use strict";

// The home page beside the banner group form, laid out for choosing a place between its boxes: every gap between two rows
// holds three places (left half, wide, right half), and the pressed one becomes the group's own. The rows are the site
// setting home.rows (HomeBannerPlaces gives the page laid out now in that form); the boxes are those the server drew. On a
// wide screen half boxes stack under each other as on the site, once the group's half banner is among them.
// homePlaces.start(layout, code) returns what place-map.js asks its owner for, arrange(document, device) and
// press(target), with value() (the pressed place for the save request, or null) and clear().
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
        let pressed = null;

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

        function gap(document, at) {
            return element(document, "place-gaps", ...Object.entries(SIDES).map(([side, name]) => {
                const place = element(document, "place-gap", name);
                Object.assign(place.dataset, { row: at, side });
                return place;
            }));
        }

        // The rows this page shows, with the group's own place where it was pressed (then not where it was before).
        function shown(document, boxes) {
            const own = `banner:${code()}`;
            const rest = new Map([...boxes].map(([key, all]) => [key, [...all]]));
            const take = keys => keys.filter(key => !(pressed && key === own)).map(key => rest.get(key)?.shift()).filter(Boolean);
            const drawn = rows.map(({ at, wide, left, right }) => ({ at, wide, own: !pressed && [...left, ...right].includes(own),
                left: take(left), right: take(right) })).filter(one => one.left.length + one.right.length);
            if (pressed) {
                const place = element(document, "site-slot");
                Object.assign(place.dataset, { slot: "HOME_COLUMN", group: code() });
                const before = drawn.findIndex(one => one.at >= pressed.row);
                drawn.splice(before < 0 ? drawn.length : before, 0, { at: pressed.row, own: true, wide: pressed.side === "WIDE",
                    left: pressed.side === "RIGHT" ? [] : [place], right: pressed.side === "RIGHT" ? [place] : [] });
            }
            return drawn;
        }

        // Half rows around the group's own half row share their columns with it.
        function stacked(drawn) {
            const mine = drawn.findIndex(one => one.own && !one.wide);
            if (mine < 0) {
                return drawn;
            }
            let from = mine;
            let to = mine + 1;
            while (from > 0 && !drawn[from - 1].wide) {
                from--;
            }
            while (to < drawn.length && !drawn[to].wide) {
                to++;
            }
            const run = drawn.slice(from, to);
            return [...drawn.slice(0, from), { ...run[0], own: false, left: run.flatMap(one => one.left), right: run.flatMap(one => one.right) },
                ...drawn.slice(to)];
        }

        function arrange(document, device) {
            if (!pages.has(document)) {
                pages.set(document, open(document));
            }
            const { part, boxes } = pages.get(document);
            let drawn = shown(document, boxes);
            if (device === "pc") {
                drawn = stacked(drawn);
            }
            const parts = [];
            drawn.forEach((one, index) => {
                if (!one.own && !drawn[index - 1]?.own) {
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

        return {
            arrange,
            press(target) {
                const place = target.closest(".place-gap");
                if (place) {
                    pressed = { row: Number(place.dataset.row), side: place.dataset.side };
                }
                return Boolean(place);
            },
            value: () => pressed && { layout, ...pressed },
            clear() {
                pressed = null;
            }
        };
    }

    window.homePlaces = { start };
})();
