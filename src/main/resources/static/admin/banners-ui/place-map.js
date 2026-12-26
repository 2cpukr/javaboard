"use strict";

// The map of the places for banners beside a form (admin/banner-places.html :: preview): the site's real page as a guest
// gets it (common-ui/site-page.js), where the server marks every place, also an empty one (fragments/banner, data-slot; a
// home column's place with its group's code), or a drawing of the app's page with the places the app has. Pressing a place
// asks the form to choose it. Nothing is saved here.
// placeMap.start(dialog, owner) returns { open(), paint(), reload(), holds(place, slot, code), words(text) }: open() when the
// form is filled, paint() when what it draws changed, reload() when the site did. The owner is the form:
//   fields            its fields whose change moves the choice
//   slots(), code()   the chosen BannerSlots and the group's code (which home column)
//   look()            optional: the slot to turn the page to and tell about after a change, or null to stay; without it
//                     the first of slots() when the page has none of them
//   has(place)        optional: whether a place on the page is chosen, when slots() and code() do not say
//   nameOf(code)      a group's name for a home column's place, if known
//   pick(place)       chooses the place (or takes it back); false when nothing can
//   refuses(place)    why pick() did not; without it offer(place) tells what can be done there, with the buttons for it
//   draws(device)     whether what it makes shows on "pc", "phone" or "app"
//   items(held, here, place)   what to draw in a place the site shows held in (here: a chosen one, and it draws there); none: its name
//   arrange(document, device)  optional: lays the home page out with more places before they are looked for, and again on a change
//   press(target)     optional: true when it took a click on the page for itself (a place not marked by the server)
//   note(device, page)   what to tell about the choice, or null
//   measured(widths)  optional: [slot, width] of each chosen place on this site's "pc" page, when that is on the screen
// Each page's and device's button says how many of the chosen places it has (count(slot), optional: of one slot).
// place(name) of what start() returns is what the server says of a BannerSlot: label, size, pages, phone, app, off, turns.
(() => {
    const SIZES = { pc: { width: 1280, height: 1330 }, phone: { width: 390, height: 860 }, app: { width: 390, height: 780 } };
    const SCREENS = { pc: "PC 웹", phone: "모바일웹", app: "앱" };
    const ROOM_AROUND = 210;
    const LEAST_HEIGHT = 320;
    const COLUMN = "HOME_COLUMN";

    const holds = (place, slot, code) => place.dataset.slot === slot && (slot !== COLUMN || place.dataset.group === code);

    function words(text) {
        const box = document.createElement("div");
        box.className = "slot-item place-words overflow-hidden rounded-2xl ring-1 ring-slate-200";
        box.textContent = text;
        return box;
    }

    function start(dialog, owner) {
        const screen = dialog.querySelector("#banner-preview-screen");
        const status = dialog.querySelector("#banner-preview-status");
        const newGroup = dialog.querySelector("#banner-preview-groups");
        const hint = status.textContent;
        const pages = [...dialog.querySelectorAll("button[data-page]")];
        const screens = [...dialog.querySelectorAll("button[data-screen]")];
        const slots = Object.fromEntries([...dialog.querySelector("#banner-places").content.children]
            .map(one => [one.dataset.slot, one.dataset]));
        let page = "HOME";
        let device = "pc";
        let asked = 0;
        let site = null; // The page in the frame: its document and what each place held.
        let refused = null; // The place pressed last, when pressing it did not choose it.

        const room = () => Math.max(LEAST_HEIGHT, window.innerHeight - ROOM_AROUND);
        const chosen = place => place.isConnected && (owner.has?.(place) ?? owner.slots().some(slot => holds(place, slot, owner.code())));
        const here = () => site ? [...site.places.keys()].filter(place => chosen(place) && place.getClientRects().length) : [];
        /** Whether the page has the slot on the device. */
        const has = (slot, onPage, on) => on === "app" ? slots[slot].app === "true" && slots[slot].page === onPage
            : slots[slot].pages.split(" ").includes(onPage) && (on === "pc" || slots[slot].phone === "true");
        const count = shown => owner.slots().filter(shown).reduce((sum, slot) => sum + (owner.count?.(slot) ?? 1), 0);

        // How many of the chosen places the button's page or device has.
        function mark(button, number) {
            const badge = button.querySelector(".place-count") ?? button.appendChild(Object.assign(document.createElement("span"),
                { className: "place-count ml-1.5 inline-flex h-5 min-w-5 items-center justify-center rounded-full bg-amber-300 px-1 text-xs font-bold text-slate-900" }));
            badge.hidden = !number;
            badge.textContent = number;
            badge.classList.toggle("inline-flex", number > 0);
        }

        function nameOf(slot) {
            const name = slot.dataset.slot === COLUMN && (owner.nameOf?.(slot.dataset.group) ?? slot.dataset.group);
            return name ? `${slots[COLUMN].label} (${name})` : slots[slot.dataset.slot]?.label ?? slot.dataset.slot;
        }

        function paint() {
            if (!site) {
                return;
            }
            for (const [slot, held] of site.places) {
                const mine = chosen(slot);
                const items = owner.items(held, mine && owner.draws(device), slot);
                items.forEach(item => item.classList.toggle("place-draft", mine && !held.includes(item)));
                slot.classList.toggle("place-chosen", mine);
                slot.classList.toggle("place-empty", items.length === 0);
                slot.title = nameOf(slot);
                // Left alone when it holds them already: a press on one taken out, if only to be put back, would be lost.
                if (!items.length || items.length !== slot.childNodes.length || items.some((item, at) => item !== slot.childNodes[at])) {
                    slot.replaceChildren(...(items.length ? items : [nameOf(slot)]));
                }
            }
            tell();
        }

        function tell() {
            const places = here();
            const wanted = owner.slots();
            pages.forEach(button => mark(button, count(slot => has(slot, button.dataset.page, device))));
            screens.forEach(button => mark(button, count(slot => pages.some(one => has(slot, one.dataset.page, button.dataset.screen)))));
            owner.measured?.(device === "pc" ? places.map(place => [place.dataset.slot, place.clientWidth]) : []);
            newGroup.hidden = true;
            const look = owner.look?.() ?? (places.length ? null : wanted[0]);
            const never = look && !pages.some(one => has(look, one.dataset.page, device));
            const off = places.find(place => slots[place.dataset.slot].off === "true");
            status.textContent = !wanted.length ? "아직 고른 자리가 없습니다. 점선 자리를 누르세요."
                : never ? `${SCREENS[device]} 화면에는 '${slots[look].label}' 위치가 나오지 않습니다.`
                : wanted.includes(COLUMN) && page === "HOME" && device !== "app" && !places.some(place => place.dataset.slot === COLUMN)
                    ? owner.arrange ? "이 그룹은 아직 첫 화면에 자리가 없습니다. 상자 사이의 '왼쪽 반 칸', '긴 배너', '오른쪽 반 칸' 가운데서 누르세요."
                        : "이 그룹은 아직 첫 화면에 자리가 없습니다. 배너 그룹 수정 창에서 자리를 고르세요."
                : !places.length ? `이 화면에는 고른 자리가 없습니다. ${wanted.map(slot => `'${slots[slot].label}' 위치는 ${pageNames(slot)}에 있습니다`).join(". ")}.`
                : off ? `꺼 둔 위치라 저장해도 나오지 않습니다. 배너 위치 관리에서 '${slots[off.dataset.slot].label}' 위치를 켜세요.`
                : owner.note(device, page) ?? hint;
            if (refused) {
                answer(); // Still so, also when the page is only drawn anew.
            }
        }

        function answer() {
            const why = owner.refuses?.(refused);
            status.textContent = why ?? owner.offer(refused);
            newGroup.hidden = Boolean(why);
        }

        const pageNames = slot => slots[slot].pages.split(" ").map(pageName).join(", ");
        const pageName = name => pages.find(button => button.dataset.page === name)?.dataset.name ?? "";

        // To the chosen place, without moving the dialog around the frame.
        function scroll() {
            const places = here();
            const box = (places.find(place => place.dataset.slot === owner.look?.()) ?? places[0])?.getBoundingClientRect();
            if (box?.height) {
                const view = site.document.defaultView;
                view.scrollTo(0, view.scrollY + box.top + box.height / 2 - view.innerHeight / 2);
            }
        }

        function choose(slot) {
            if (owner.pick(slot)) {
                changed();
            } else {
                refused = slot;
                answer();
            }
        }

        const changed = () => owner.fields[0].dispatchEvent(new Event("change", { bubbles: true }));

        // Every place on the page and what the server drew in it (a place keeps that while the owner arranges the page).
        function find(document, known = new Map()) {
            if (page === "HOME" && device !== "app") {
                owner.arrange?.(document, device);
            }
            return new Map([...document.querySelectorAll(".site-slot[data-slot]")].map(slot =>
                [slot, known.get(slot) ?? [...slot.children].map(item => {
                    if (item.localName !== "ins") {
                        return item;
                    }
                    const box = words("구글 애드센스");
                    box.dataset.item = item.dataset.item;
                    return box;
                })]));
        }

        // Only looked at: nothing on the page is followed, sent or reached with the keyboard (the form's list is).
        function ready(frame) {
            const document = frame.contentDocument;
            site = { document, places: find(document) };
            document.addEventListener("click", event => {
                event.preventDefault();
                event.stopPropagation();
                const slot = event.target.closest(".site-slot");
                if (owner.press?.(event.target)) {
                    changed(); // The place pressed is in sight already.
                } else if (slot) {
                    choose(slot);
                }
            }, true);
            // A click left the keyboard with the page: Esc is the dialog's all the same.
            document.addEventListener("keydown", event => {
                if (event.key === "Escape") {
                    event.preventDefault();
                    dialog.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true, cancelable: true }));
                }
            });
            paint();
            scroll();
        }

        function appPage() {
            const drawn = new DOMParser().parseFromString("<!doctype html><title></title>", "text/html");
            drawn.body.append(drawn.importNode(dialog.querySelector(`template.app-page[data-page="${page}"]`).content, true));
            return drawn;
        }

        function addStyle(document, address) {
            const style = document.createElement("link");
            style.rel = "stylesheet";
            style.href = address;
            document.head.append(style);
        }

        async function load() {
            const turn = ++asked;
            site = refused = null;
            pages.forEach(button => button.setAttribute("aria-pressed", String(button.dataset.page === page)));
            screens.forEach(button => button.setAttribute("aria-pressed", String(button.dataset.screen === device)));
            fit();
            const real = device === "app" ? appPage()
                : await window.sitePage.read(pages.find(button => button.dataset.page === page).dataset.address, device);
            if (turn !== asked) {
                return;
            }
            if (!real) {
                screen.replaceChildren();
                status.textContent = "이 화면을 불러오지 못했습니다. 사이트가 점검 중이거나 비회원이 볼 수 없는 화면입니다.";
                return;
            }
            if (device === "app") {
                addStyle(real, screen.dataset.appStyle);
            }
            addStyle(real, screen.dataset.style);
            real.querySelectorAll("a, button, input, select, textarea, [tabindex]").forEach(one => { one.tabIndex = -1; });
            window.sitePage.show(screen, window.sitePage.html(real), { size: SIZES[device], room: room(), title: "배너 자리 화면",
                ready: frame => turn === asked && ready(frame) });
        }

        function fit() {
            window.sitePage.fit(screen, screen.lastElementChild, SIZES[device], room());
        }

        // The page that shows the chosen place, when the one on the screen does not.
        function follow() {
            refused = null;
            if (site) {
                site.places = find(site.document, site.places);
            }
            const wanted = owner.look ? owner.look() : here().length ? null : owner.slots()[0];
            const button = wanted && !has(wanted, page, device)
                && pages.find(one => has(wanted, one.dataset.page, device) && !one.disabled);
            if (button) {
                page = button.dataset.page;
                load();
            } else {
                paint();
                scroll();
            }
        }

        for (const button of pages) {
            button.addEventListener("click", () => { page = button.dataset.page; load(); });
        }
        for (const button of screens) {
            button.addEventListener("click", () => { device = button.dataset.screen; load(); });
        }
        // A text box as it is typed in: told once it is left, the page would be drawn anew under the press that left it.
        owner.fields.forEach(field => field.addEventListener(field.type === "text" ? "input" : "change", follow));
        window.addEventListener("resize", () => dialog.open && fit());
        dialog.addEventListener("close", event => {
            if (event.target === dialog) {
                asked++;
                site = null;
                screen.replaceChildren();
            }
        });

        return {
            holds, paint, words,
            place: name => slots[name],
            // The site's pages as they are now, with the choice made so far.
            reload() {
                window.sitePage.forget();
                load();
            },
            open() {
                window.sitePage.forget(); // It may have changed since the form was open last.
                page = "HOME";
                device = "pc";
                const [first] = owner.slots();
                const wanted = first && pages.find(button => has(first, button.dataset.page, device) && !button.disabled);
                if (wanted) {
                    page = wanted.dataset.page;
                }
                queueMicrotask(load); // The dialog opens after its form is filled; until then nothing has a size.
            }
        };
    }

    window.placeMap = { start };
})();
