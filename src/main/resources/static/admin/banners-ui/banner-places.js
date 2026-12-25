"use strict";

// The banner form's preview (admin/banners.html): the site's real page as a guest gets it (common-ui/site-page.js), where
// the server marks every place for banners, also an empty one (fragments/banner, data-slot; a home column's place with
// its group's code). Pressing a place chooses a group that shows there, and the banner being made is drawn in the
// chosen group's place among the banners already there, in the site's order. Nothing is saved here.
// bannerPlaces.start(dialog, form) returns { open(id) }, called when the form is filled (id: the banner, null for a new one).
(() => {
    const SIZES = { pc: { width: 1280, height: 1330 }, phone: { width: 390, height: 860 } };
    const ROOM_AROUND = 210;
    const LEAST_HEIGHT = 320;
    const COLUMN = "HOME_COLUMN";

    function start(dialog, form) {
        const screen = document.querySelector("#banner-preview-screen");
        const status = document.querySelector("#banner-preview-status");
        const newGroup = document.querySelector("#banner-preview-groups");
        const image = document.querySelector("#image-preview");
        const hint = status.textContent;
        const pages = [...dialog.querySelectorAll("button[data-page]")];
        const screens = [...dialog.querySelectorAll("button[data-screen]")];
        const slots = Object.fromEntries([...document.querySelector("#banner-places").content.children]
            .map(one => [one.dataset.slot, one.dataset]));
        const groups = [...form.elements.groupId.options];
        // Where each banner stands in the site's order: its group's place in the list, its own number, its age.
        const order = new Map([...document.querySelectorAll(".edit-banner")].map(({ dataset }) => [dataset.id,
            [groups.findIndex(group => group.value === dataset.groupId), Number(dataset.sortOrder), Number(dataset.id)]]));
        let editing = null;
        let page = "HOME";
        let device = "pc";
        let asked = 0;
        let site = null; // The page in the frame: its document and what each place held.

        const chosen = () => form.elements.groupId.selectedOptions[0];
        const room = () => Math.max(LEAST_HEIGHT, window.innerHeight - ROOM_AROUND);
        const holds = (slot, group) => slot.dataset.slot === group.dataset.slot
            && (slot.dataset.slot !== COLUMN || slot.dataset.group === group.dataset.code);
        const place = () => site && [...site.places.keys()].find(slot => holds(slot, chosen()));
        const before = (one, other) => {
            const at = one.findIndex((value, index) => value !== other[index]);
            return at >= 0 && one[at] < other[at];
        };

        function nameOf(slot) {
            const group = slot.dataset.slot === COLUMN && groups.find(one => holds(slot, one));
            return group ? `${slots[COLUMN].label} (${group.dataset.name})` : slots[slot.dataset.slot]?.label ?? slot.dataset.slot;
        }

        function words(document, text) {
            const box = document.createElement("div");
            box.className = "slot-item place-words overflow-hidden rounded-2xl ring-1 ring-slate-200";
            box.textContent = text;
            return box;
        }

        function draft(document) {
            let box;
            if (form.elements.type.value !== "IMAGE") {
                box = words(document, "구글 애드센스 광고가 나올 자리");
            } else if (image.hidden) {
                box = words(document, "이미지를 고르면 여기에 나옵니다");
            } else {
                box = document.createElement("div");
                box.className = "slot-item overflow-hidden rounded-2xl bg-white shadow-sm ring-1 ring-slate-200";
                const picture = document.createElement("img");
                picture.className = "block h-auto w-full";
                picture.src = image.src;
                picture.alt = "";
                box.append(picture);
            }
            box.classList.add("place-draft");
            return box;
        }

        const shownOn = () => form.elements.device.value === "ALL"
            || (form.elements.device.value === "MOBILE") === (device === "phone");

        // The chosen place with the banner being made, every other one as the site shows it now.
        function paint() {
            if (!site) {
                return;
            }
            const mine = [groups.indexOf(chosen()), Number(form.elements.sortOrder.value) || 0, Number(editing ?? Infinity)];
            for (const [slot, held] of site.places) {
                const items = held.filter(item => item.dataset.item !== editing);
                const here = holds(slot, chosen());
                if (here && shownOn()) {
                    const next = items.findIndex(item => before(mine, order.get(item.dataset.item) ?? mine));
                    items.splice(next < 0 ? items.length : next, 0, draft(site.document));
                }
                slot.classList.toggle("place-chosen", here);
                slot.classList.toggle("place-empty", items.length === 0);
                slot.title = nameOf(slot);
                slot.replaceChildren(...(items.length ? items : [nameOf(slot)]));
            }
            tell();
        }

        function tell() {
            const slot = place();
            const { label } = slots[chosen().dataset.slot];
            newGroup.hidden = true;
            status.textContent = !slot && chosen().dataset.slot === COLUMN && page === "HOME"
                    ? `이 그룹은 아직 첫 화면에 자리가 없습니다. 사이트 설정의 home.left나 home.right에 banner:${chosen().dataset.code}를 적으면 나옵니다.`
                : !slot && slots[chosen().dataset.slot].page === page || slot && !slot.getClientRects().length
                    ? `${device === "phone" ? "휴대폰" : "이"} 화면에는 '${label}' 자리가 나오지 않습니다.`
                : !slot ? `'${label}' 자리는 ${pageName(slots[chosen().dataset.slot].page)} 화면에 있습니다.`
                : !shownOn() ? `보일 기기를 ${device === "phone" ? "PC" : "모바일"}로 골라서 이 화면에는 나오지 않습니다.`
                : chosen().dataset.active !== "true" ? "비활성 그룹이라 저장해도 사이트에 나오지 않습니다."
                : hint;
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
            const here = groups.filter(group => holds(slot, group));
            if (here.includes(chosen())) {
                return;
            }
            if (!here.length) {
                status.textContent = `'${nameOf(slot)}' 자리에는 배너 그룹이 없습니다.`;
                newGroup.hidden = false;
                return;
            }
            form.elements.groupId.value = (here.find(group => group.dataset.active === "true") ?? here[0]).value;
            paint();
        }

        // Only looked at: nothing on the page is followed, sent or reached with the keyboard (the group list is).
        function ready(frame) {
            const document = frame.contentDocument;
            site = { document, places: new Map([...document.querySelectorAll(".site-slot[data-slot]")].map(slot =>
                [slot, [...slot.children].map(item => {
                    if (item.localName !== "ins") {
                        return item;
                    }
                    const box = words(document, "구글 애드센스");
                    box.dataset.item = item.dataset.item;
                    return box;
                })])) };
            document.addEventListener("click", event => {
                event.preventDefault();
                event.stopPropagation();
                const slot = event.target.closest(".site-slot");
                if (slot) {
                    choose(slot);
                }
            }, true);
            paint();
            scroll();
        }

        async function load() {
            const turn = ++asked;
            site = null;
            pages.forEach(button => button.setAttribute("aria-pressed", String(button.dataset.page === page)));
            screens.forEach(button => button.setAttribute("aria-pressed", String(button.dataset.screen === device)));
            fit();
            const real = await window.sitePage.read(pages.find(button => button.dataset.page === page).dataset.address, device);
            if (turn !== asked) {
                return;
            }
            if (!real) {
                screen.replaceChildren();
                status.textContent = "이 화면을 불러오지 못했습니다. 사이트가 점검 중이거나 비회원이 볼 수 없는 화면입니다.";
                return;
            }
            const style = real.createElement("link");
            style.rel = "stylesheet";
            style.href = screen.dataset.style;
            real.head.append(style);
            real.querySelectorAll("a, button, input, select, textarea, [tabindex]").forEach(one => { one.tabIndex = -1; });
            window.sitePage.show(screen, window.sitePage.html(real), { size: SIZES[device], room: room(), title: "배너 미리보기 화면",
                ready: frame => turn === asked && ready(frame) });
        }

        function fit() {
            window.sitePage.fit(screen, screen.lastElementChild, SIZES[device], room());
        }

        // The page that shows the chosen place, when the one on the screen does not.
        function follow() {
            const wanted = slots[chosen().dataset.slot].page;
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
        form.elements.groupId.addEventListener("change", follow);
        for (const field of [form.elements.sortOrder, ...form.elements.type, ...form.elements.device]) {
            field.addEventListener("input", paint);
        }
        // Told once the upload is done, without an event.
        new MutationObserver(paint).observe(image, { attributes: true, attributeFilter: ["src", "hidden"] });
        window.addEventListener("resize", () => dialog.open && fit());
        dialog.addEventListener("close", event => {
            if (event.target === dialog) {
                asked++;
                site = null;
                screen.replaceChildren();
            }
        });

        return {
            open(id) {
                editing = id;
                page = "HOME";
                device = "pc";
                const wanted = pages.find(button => button.dataset.page === slots[chosen().dataset.slot].page);
                if (wanted && !wanted.disabled) {
                    page = wanted.dataset.page;
                }
                queueMicrotask(load); // The dialog opens after its form is filled; until then nothing has a size.
            }
        };
    }

    window.bannerPlaces = { start };
})();
