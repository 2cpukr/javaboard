"use strict";

// The map of the places for banners beside a form (admin/banner-places.html :: preview): the site's real page as a guest
// gets it (common-ui/site-page.js), where the server marks every place, also an empty one (fragments/banner, data-slot; a
// home column's place with its group's code), or a drawing of the app's page with the places the app has. Pressing a place
// asks the form to choose it. Nothing is saved here.
// placeMap.start(dialog, owner) returns { open(), paint(), reload(), holds(place, slot, code), words(text) }: open() when the
// form is filled, paint() when what it draws changed, reload() when the site did. The owner is the form:
//   fields            its fields whose change moves the choice
//   slot(), code()    the chosen BannerSlot and the group's code (which home column)
//   nameOf(code)      a group's name for a home column's place, if known
//   pick(place)       chooses the place; false when nothing can
//   refuses(place)    optional: why pick() did not, when it is not that no group shows there
//   draws(device)     whether what it makes shows on "pc", "phone" or "app"
//   items(held, here) what to draw in a place the site shows held in (here: the chosen one, and it draws there); none: its name
//   arrange(document, device)  optional: lays the home page out with more places before they are looked for, and again on a change
//   press(target)     optional: true when it took a click on the page for itself (a place not marked by the server)
//   note(device)      what to tell about the choice, or null
//   measured(width)   optional: how wide the chosen place is on this site's "pc" page, 0 when that is not on the screen
// place(name) of what start() returns is what the server says of a BannerSlot: label, size, page, off, turns.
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

        const room = () => Math.max(LEAST_HEIGHT, window.innerHeight - ROOM_AROUND);
        const chosen = place => place.isConnected && holds(place, owner.slot(), owner.code());
        const place = () => site && [...site.places.keys()].find(chosen);

        function nameOf(slot) {
            const name = slot.dataset.slot === COLUMN && (owner.nameOf?.(slot.dataset.group) ?? slot.dataset.group);
            return name ? `${slots[COLUMN].label} (${name})` : slots[slot.dataset.slot]?.label ?? slot.dataset.slot;
        }

        function paint() {
            if (!site) {
                return;
            }
            for (const [slot, held] of site.places) {
                const here = chosen(slot);
                const items = owner.items(held, here && owner.draws(device));
                items.forEach(item => item.classList.toggle("place-draft", !held.includes(item)));
                slot.classList.toggle("place-chosen", here);
                slot.classList.toggle("place-empty", items.length === 0);
                slot.title = nameOf(slot);
                slot.replaceChildren(...(items.length ? items : [nameOf(slot)]));
            }
            tell();
        }

        function tell() {
            const slot = place();
            owner.measured?.(device === "pc" && slot ? slot.clientWidth : 0);
            const { label, page: shownOn, off } = slots[owner.slot()];
            const missing = slot ? !slot.getClientRects().length : [page, "EVERY"].includes(shownOn);
            newGroup.hidden = true;
            status.textContent = !slot && owner.slot() === COLUMN && page === "HOME" && device !== "app"
                    ? owner.arrange ? "이 그룹은 아직 첫 화면에 자리가 없습니다. 상자 사이의 '왼쪽 반 칸', '긴 배너', '오른쪽 반 칸' 가운데 하나를 누르세요."
                        : "이 그룹은 아직 첫 화면에 자리가 없습니다. 배너 그룹 수정 창에서 자리를 고르세요."
                : missing ? `${SCREENS[device]} 화면에는 '${label}' 위치가 나오지 않습니다.`
                : !slot ? `'${label}' 위치는 ${pageName(shownOn)} 화면에 있습니다.`
                : off === "true" ? `꺼 둔 위치라 저장해도 나오지 않습니다. 배너 위치 관리에서 '${label}' 위치를 켜세요.`
                : owner.note(device) ?? hint;
        }

        const pageName = name => pages.find(button => button.dataset.page === name)?.textContent ?? "";

        // To the chosen place, without moving the dialog around the frame.
        function scroll() {
            const box = place()?.getBoundingClientRect();
            if (box?.height) {
                const view = site.document.defaultView;
                view.scrollTo(0, view.scrollY + box.top + box.height / 2 - view.innerHeight / 2);
            }
        }

        function choose(slot) {
            if (chosen(slot)) {
                return;
            }
            if (!owner.pick(slot)) {
                const why = owner.refuses?.(slot);
                status.textContent = why ?? `'${nameOf(slot)}' 자리에는 배너 그룹이 없습니다.`;
                newGroup.hidden = Boolean(why);
                return;
            }
            changed();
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
                    changed();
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
            site = null;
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
            if (site) {
                site.places = find(site.document, site.places);
            }
            const wanted = slots[owner.slot()].page;
            const button = pages.find(one => one.dataset.page === wanted);
            if (!place() && wanted !== page && button && !button.disabled) {
                page = wanted;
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
        owner.fields.forEach(field => field.addEventListener("change", follow));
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
                page = "HOME";
                device = "pc";
                const wanted = pages.find(button => button.dataset.page === slots[owner.slot()].page);
                if (wanted && !wanted.disabled) {
                    page = wanted.dataset.page;
                }
                queueMicrotask(load); // The dialog opens after its form is filled; until then nothing has a size.
            }
        };
    }

    window.placeMap = { start };
})();
