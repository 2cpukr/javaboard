"use strict";

// The home page beside the banner group form, laid out for choosing a place between its boxes: every gap between two rows
// holds three places (left half, wide, right half; on a phone, which has one column, the wide one only); a pressed one
// becomes the group's own on that device ("pc" or "phone"), and pressing one of its own takes it off there (it stays marked
// until saved, so it can be pressed again). The rows are the site setting home.rows (HomeBannerPlaces gives the page laid out
// now in that form; banner:<code>:pc and :phone are on that device only); the boxes are those the server drew (a phone shows the banners
// only, so its places are before and after each of them). On a wide
// screen half boxes stack under each other as on the site around the group's own half banners, with a place for another half
// between them.
// homePlaces.start(layout, code) returns what place-map.js asks its owner for, arrange(document, device), press(target)
// and has(place), with count(device) (its places there now), added(place) (one not saved yet), all(on, device) (its saved
// places there kept, or those it has on the other device taken over, or all taken off), beside(other) (a place right after
// each of that group's, on the same device), value() (what changed, for the save
// request, or null) and clear() (back to what is saved).
(() => {
    const SIDES = { LEFT: "왼쪽 반 칸", WIDE: "긴 배너", RIGHT: "오른쪽 반 칸" };
    const SHOWN = { pc: Object.keys(SIDES), phone: ["WIDE"] };
    const COLUMNS = "grid grid-cols-1 gap-4";

    // A box of a line: its code on the page and the only device that has it, if not both.
    function box(text) {
        const [, key, only] = text.split(/\s+/)[0].match(/^(banner:[^:]+|[^:]+)(?::(pc|phone))?$/) ?? [null, text];
        return { key, only };
    }

    function row(line, at) {
        const halves = line.split("|").map(half => half.trim());
        const boxes = halves.map(half => half ? [box(half)] : []);
        return { at, wide: halves.length === 1, left: boxes[0], right: boxes[1] ?? [] };
    }

    function start(layout, code) {
        const rows = layout.split("\n").filter(Boolean).map(row);
        const pages = new WeakMap(); // A page's boxes by their code in the setting, in the order it shows them.
        let added = []; // Pressed gaps: { row, side, device }, the row they come before.
        let removed = []; // Its places in the layout that were pressed: { row, side, device }.
        const same = (one, other) => one.row === other.row && one.side === other.side && one.device === other.device;
        const own = () => `banner:${code()}`;
        const on = (half, device) => half.filter(({ only }) => !only || only === device);
        const holdsOwn = (half, device) => on(half, device).some(({ key }) => key === own());
        const saved = device => rows.flatMap(({ at, wide, left, right }) => [[left, wide ? "WIDE" : "LEFT"], [right, "RIGHT"]]
            .filter(([half]) => holdsOwn(half, device)).map(([, side]) => ({ row: at, side, device })));
        const at = ({ dataset }) => ({ row: Number(dataset.row), side: dataset.side, device: dataset.device });
        const kept = device => saved(device).filter(place => !removed.some(one => same(one, place)));
        const addedOn = device => added.filter(place => place.device === device);

        function boxesOf(document) {
            const boxes = new Map();
            for (const box of document.querySelectorAll("#content :is([data-list], .board-widget[data-board], .site-slot[data-group])")) {
                const key = box.dataset.list ?? box.dataset.board ?? `banner:${box.dataset.group}`;
                boxes.set(key, [...boxes.get(key) ?? [], box]);
            }
            return boxes;
        }

        // The page's boxes move into one part of their own, so they can be laid out again and again. A phone's page has no
        // boxes but one list of posts (index.html #phone-posts) with the first banner within it and the others under it.
        function open(document) {
            const boxes = boxesOf(document);
            const posts = document.querySelector("#phone-posts");
            if (posts) {
                const [part, under] = [element(document, "space-y-4"), element(document, "space-y-4")];
                posts.querySelector("ul").after(part);
                posts.append(under);
                return { part, under, boxes };
            }
            const old = [...document.querySelectorAll("#home-columns, #content > #recent-posts, #content > .board-group")];
            const part = element(document, "space-y-4");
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

        function gapFor(document, row, side, device) {
            const place = element(document, "place-gap", SIDES[side]);
            Object.assign(place.dataset, { row, side, device });
            return place;
        }

        const gap = (document, row, device) =>
            element(document, "place-gaps", ...SHOWN[device].map(side => gapFor(document, row, side, device)));

        // The rows this page shows, with the group's own places also where gaps were pressed.
        function shown(document, boxes, device) {
            const rest = new Map([...boxes].map(([key, all]) => [key, [...all]]));
            const mark = (place, row, side) => Object.assign(place.dataset, { slot: "HOME_COLUMN", group: code(), row, side, device });
            const half = (box, row, side) => on(box, device).map(({ key }) => {
                const one = rest.get(key)?.shift();
                if (one && key === own()) {
                    mark(one, row, side);
                }
                return one;
            }).filter(Boolean);
            const drawn = [];
            for (const { at: row, wide, left, right } of [...rows, { at: rows.length, left: [], right: [] }]) {
                for (const { side } of addedOn(device).filter(place => place.row === row)) {
                    const place = element(document, "site-slot");
                    mark(place, row, side);
                    drawn.push({ at: row, own: true, wide: side === "WIDE", left: side === "RIGHT" ? [] : [place], right: side === "RIGHT" ? [place] : [] });
                }
                drawn.push({ at: row, wide, own: holdsOwn([...left, ...right], device), left: half(left, row, wide ? "WIDE" : "LEFT"), right: half(right, row, "RIGHT") });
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
                        ? [gapFor(document, one.at, side, "pc"), ...one[half]] : one[half]);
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
            const { part, under, boxes } = pages.get(document);
            let drawn = shown(document, boxes, device);
            if (device === "pc") {
                drawn = stacked(document, drawn);
            }
            const parts = [];
            drawn.forEach((one, index) => {
                if (!(one.ownFirst ?? one.own) && !drawn[index - 1]?.own) {
                    parts.push(gap(document, one.at, device));
                }
                parts.push(one.wide ? element(document, `${COLUMNS} home-wide`, ...one.left)
                    : element(document, `${COLUMNS} md:grid-cols-2`, element(document, "min-w-0 space-y-4", ...one.left),
                        element(document, "min-w-0 space-y-4", ...one.right)));
            });
            if (!drawn.at(-1)?.own) {
                parts.push(gap(document, rows.length, device));
            }
            // Up to the first banner within the list, the rest under it, as the site shows them (HomeLayout.phone).
            const first = parts.findIndex(one => !one.matches(".place-gaps"));
            under?.replaceChildren(...parts.splice(first < 0 ? parts.length : first + 1));
            part.replaceChildren(...parts);
        }

        // A gap next to a saved place is never offered, so a row and side name one of the two.
        const isAdded = place => added.some(one => same(one, at(place))) && !saved(place.dataset.device).some(one => same(one, at(place)));

        // The places it has on the other device, as places to add on this one: before the same row, or after the box a right half is beside.
        function fromOther(device) {
            const other = device === "pc" ? "phone" : "pc";
            return [...kept(other).map(({ row, side }) => ({ row: side === "RIGHT" && rows[row].left.length ? row + 1 : row, side })), ...addedOn(other)]
                .map(({ row, side }) => ({ row, side, device }));
        }

        const sent = ({ row, side, device }) => ({ row, side, screen: device.toUpperCase() });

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
            has: place => isAdded(place) || kept(place.dataset.device).some(one => same(one, at(place))),
            added: isAdded,
            count: device => device === "app" ? 0 : kept(device).length + addedOn(device).length,
            all(on, device) {
                added = added.filter(place => place.device !== device);
                removed = removed.filter(place => place.device !== device);
                if (!on) {
                    removed.push(...saved(device));
                } else if (!saved(device).length) {
                    added.push(...fromOther(device));
                }
            },
            beside(other) {
                added = rows.flatMap(({ at: row, wide, left, right }) => [[left, wide ? "WIDE" : "LEFT"], [right, "RIGHT"]]
                    .flatMap(([half, side]) => Object.keys(SHOWN)
                        .filter(device => on(half, device).some(({ key }) => key === `banner:${other}`))
                        .map(device => ({ row: row + 1, side, device }))));
            },
            value: () => added.length + removed.length ? { layout, added: added.map(sent), removed: removed.map(sent) } : null,
            clear() {
                added = [];
                removed = [];
            }
        };
    }

    window.homePlaces = { start };
})();
