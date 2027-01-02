"use strict";

// The map of the places for banners beside a form (admin/banner-places.html :: preview): the site's real page as a guest
// gets it (common-ui/site-page.js), where the server marks every place, also an empty one (fragments/banner, data-slot; a
// home column's place with its group's code), or a drawing of the app's page with the places the app has. Pressing a place
// asks the form to choose it on the device shown ("pc", "phone" or "app"), whatever is chosen on the others. Nothing is
// saved here.
// placeMap.start(dialog, owner) returns { open(slot, device), paint(), reload(), holds(place, slot, code), words(text),
// anchor(place) }: open() when the form is filled (on the page and device of the place named, or of the first one chosen),
// paint() when what it draws changed, reload() when the site did; anchor() is a place on the page to put a box beside
// (askBox). The owner is the form:
//   fields            its fields whose change moves the choice
//   slots(device), code()   the BannerSlots chosen on the device and the group's code (which home column)
//   look()            optional: the slot to turn the page to and tell about after a change, or null to stay; without it
//                     the first of slots() when the page has none of them
//   turn()            optional: the device to turn to after a change, or null to stay
//   shows(device)     optional: told of the device that is shown
//   has(place)        optional: whether a place on the page is chosen, when slots() and code() do not say
//   taken(place, device)   optional: whether it is not for choosing, being another's
//   nameOf(code)      a group's name for a home column's place, if known
//   pick(place, device)   chooses the place (or takes it back); false when nothing can
//   refuses(place)    why pick() did not; without it offer(place, device) tells what can be done there, with the buttons for it
//   draws(device)     whether what it makes shows on the device
//   items(held, here, place, device)   what to draw in a place the site shows held in (here: a chosen one, and it draws there); none: its name
//   arrange(document, device)  optional: lays the home page out with more places before they are looked for, and again on a change
//   press(target)     optional: true when it took a click on the page for itself (a place not marked by the server)
//   looks             optional: true when the places are only looked at: nothing is pressed, no other place is shown, and
//                     note(device, page, places) tells of the chosen ones in sight, if any
//   note(device, page)   what to tell about the choice, or null
//   measured(widths, device)   optional: [slot, width] of each chosen place on the page on the screen
// Each page's and device's button says how many of the places chosen there it has (count(slot, device), optional: of one slot).
// place(name) of what start() returns is what the server says of a BannerSlot: label, size, pages, phone, app, off, turns.
// placeMap.SCREENS are the devices by what to call them.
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
        const { id } = dialog.querySelector("[data-place-map]");
        const screen = dialog.querySelector(`#${id}-screen`);
        const status = dialog.querySelector(`#${id}-status`);
        const newGroup = dialog.querySelector("#banner-preview-groups");
        const hint = status.textContent;
        const pages = [...dialog.querySelectorAll("button[data-page]")];
        const screens = [...dialog.querySelectorAll("button[data-screen]")];
        const slots = Object.fromEntries([...document.querySelector("#banner-places").content.children]
            .map(one => [one.dataset.slot, one.dataset]));
        let page = "HOME";
        let device = "pc";
        let asked = 0;
        let site = null; // The page in the frame: its document and what each place held.
        let refused = null; // The place pressed last, when pressing it did not choose it.

        const room = () => Math.max(LEAST_HEIGHT, window.innerHeight - ROOM_AROUND);
        const chosen = place => place.isConnected && (owner.has?.(place) ?? owner.slots(device).some(slot => holds(place, slot, owner.code())));
        const here = () => site ? [...site.places.keys()].filter(place => chosen(place) && place.getClientRects().length) : [];
        /** Whether the page has the slot on the device. */
        const has = (slot, onPage, on) => on === "app" ? slots[slot].app === "true" && slots[slot].page === onPage
            : slots[slot].pages.split(" ").includes(onPage) && (on === "pc" || slots[slot].phone === "true");
        /** How many of the places chosen on the device those that are shown are. */
        const count = (on, shown) => owner.slots(on).filter(shown).reduce((sum, slot) => sum + (owner.count?.(slot, on) ?? 1), 0);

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
                slot.classList.toggle("place-unseen", Boolean(owner.looks) && !mine);
                const items = owner.items(held, mine && owner.draws(device), slot, device);
                items.forEach(item => item.classList.toggle("place-draft", mine && !owner.looks && !held.includes(item)));
                slot.classList.toggle("place-chosen", mine);
                slot.classList.toggle("place-taken", Boolean(owner.taken?.(slot, device)));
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
            const wanted = owner.slots(device);
            pages.forEach(button => mark(button, count(device, slot => has(slot, button.dataset.page, device))));
            screens.forEach(button => mark(button, count(button.dataset.screen, () => true)));
            owner.measured?.(places.map(place => [place.dataset.slot, place.clientWidth]), device);
            if (owner.looks) {
                status.textContent = owner.note(device, page, places);
                return;
            }
            if (newGroup) {
                newGroup.hidden = true;
            }
            const off = places.find(place => slots[place.dataset.slot].off === "true");
            status.textContent = !wanted.length ? `${SCREENS[device]}에는 고른 자리가 없습니다. 점선 자리를 누르세요.`
                : wanted.includes(COLUMN) && page === "HOME" && device !== "app" && !places.some(place => place.dataset.slot === COLUMN)
                    ? owner.arrange ? `${SCREENS[device]} 첫 화면에는 아직 자리가 없습니다. 상자 사이의 점선 자리를 누르세요.`
                        : `이 그룹은 아직 ${SCREENS[device]} 첫 화면에 자리가 없습니다. 배너 그룹 수정 창에서 자리를 고르세요.`
                : !places.length ? `이 화면에는 고른 자리가 없습니다. ${wanted.map(slot => `'${slots[slot].label}' 위치는 ${pageNames(slot)}에 있습니다`).join(". ")}.`
                : off ? `꺼 둔 위치라 저장해도 나오지 않습니다. 배너 위치 관리에서 '${slots[off.dataset.slot].label}' 위치를 켜세요.`
                : owner.note(device, page) ?? hint;
            if (refused) {
                answer(); // Still so, also when the page is only drawn anew.
            }
        }

        function answer() {
            const why = owner.refuses?.(refused);
            status.textContent = why ?? owner.offer(refused, device);
            if (newGroup) {
                newGroup.hidden = Boolean(why);
            }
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
            if (owner.pick(slot, device)) {
                changed();
            } else {
                refused = slot;
                answer();
            }
        }

        const changed = () => owner.fields[0].dispatchEvent(new Event("change", { bubbles: true }));

        // Where a place on the page in the frame is in this window; it was pressed, so it is in sight.
        const anchor = place => ({
            scrollIntoView() {},
            getBoundingClientRect() {
                const frame = screen.getBoundingClientRect();
                const scale = frame.width / SIZES[device].width;
                const { left, top, width, height } = place.getBoundingClientRect();
                return new DOMRect(frame.left + left * scale, frame.top + top * scale, width * scale, height * scale);
            }
        });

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
                if (owner.looks || site?.document !== document) {
                    return; // Nothing to press; or another page or device was asked for: this one stays in sight only until that is there.
                }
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
            screen.removeAttribute("aria-busy");
            paint();
            scroll();
        }

        function appPage() {
            const drawn = new DOMParser().parseFromString("<!doctype html><title></title>", "text/html");
            drawn.body.append(drawn.importNode(document.querySelector(`template.app-page[data-page="${page}"]`).content, true));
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
            screen.setAttribute("aria-busy", "true");
            pages.forEach(button => button.setAttribute("aria-pressed", String(button.dataset.page === page)));
            screens.forEach(button => button.setAttribute("aria-pressed", String(button.dataset.screen === device)));
            owner.shows?.(device);
            fit();
            const real = device === "app" ? appPage()
                : await window.sitePage.read(pages.find(button => button.dataset.page === page).dataset.address, device);
            if (turn !== asked) {
                return;
            }
            if (!real) {
                screen.removeAttribute("aria-busy");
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

        // The device and page that show the chosen place, when those on the screen do not.
        function follow() {
            refused = null;
            if (site) {
                site.places = find(site.document, site.places);
            }
            const on = owner.turn?.() ?? device;
            const wanted = owner.look ? owner.look() : here().length ? null : owner.slots(on)[0];
            const button = wanted && !has(wanted, page, on)
                && pages.find(one => has(wanted, one.dataset.page, on) && !one.disabled);
            if (button || on !== device) {
                page = button ? button.dataset.page : page;
                device = on;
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
            holds, paint, words, anchor,
            place: name => slots[name],
            // The site's pages as they are now, with the choice made so far.
            reload() {
                window.sitePage.forget();
                load();
            },
            open(slot, on = Object.keys(SCREENS).find(one => owner.slots(one).length) ?? "pc") {
                window.sitePage.forget(); // It may have changed since the form was open last.
                page = "HOME";
                device = on;
                const first = slot ?? owner.slots(device)[0];
                const wanted = first && pages.find(button => has(first, button.dataset.page, device) && !button.disabled);
                if (wanted) {
                    page = wanted.dataset.page;
                }
                queueMicrotask(load); // The dialog opens after its form is filled; until then nothing has a size.
            }
        };
    }

    window.placeMap = { start, SCREENS };
})();
