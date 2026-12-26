"use strict";

// The banner form's preview (admin/banners.html): pressing a place on the map (place-map.js) chooses a group that shows
// there, and the banner being made is drawn in the chosen group's place among the banners already there, in the site's
// order. Nothing is saved here.
// bannerPlaces.start(dialog, form) returns { open(id) }, called when the form is filled (id: the banner, null for a new one).
(() => {
    function start(dialog, form) {
        const image = document.querySelector("#image-preview");
        const groups = [...form.elements.groupId.options];
        // Where each banner stands in the site's order: its group's place in the list, its own number, its age.
        const order = new Map([...document.querySelectorAll(".edit-banner")].map(({ dataset }) => [dataset.id,
            [groups.findIndex(group => group.value === dataset.groupId), Number(dataset.sortOrder), Number(dataset.id)]]));
        let editing = null;

        const chosen = () => form.elements.groupId.selectedOptions[0];
        const adsense = () => form.elements.type.value !== "IMAGE";
        const before = (one, other) => {
            const at = one.findIndex((value, index) => value !== other[index]);
            return at >= 0 && one[at] < other[at];
        };

        function draft() {
            if (adsense()) {
                return map.words("구글 애드센스 광고가 나올 자리");
            }
            if (image.hidden) {
                return map.words("이미지를 고르면 여기에 나옵니다");
            }
            const box = document.createElement("div");
            box.className = "slot-item overflow-hidden rounded-2xl bg-white shadow-sm ring-1 ring-slate-200";
            const picture = document.createElement("img");
            picture.className = "block h-auto w-full";
            picture.src = image.src;
            picture.alt = "";
            box.append(picture);
            return box;
        }

        const forDevice = device => form.elements.device.value === "ALL"
            || (form.elements.device.value === "PC") === (device === "pc");

        const map = window.placeMap.start(dialog, {
            fields: [form.elements.groupId],
            slot: () => chosen().dataset.slot,
            code: () => chosen().dataset.code,
            nameOf: code => groups.find(group => group.dataset.code === code)?.dataset.name,
            pick(place) {
                const here = groups.filter(group => map.holds(place, group.dataset.slot, group.dataset.code));
                if (here.length) {
                    form.elements.groupId.value = (here.find(group => group.dataset.active === "true") ?? here[0]).value;
                }
                return here.length > 0;
            },
            draws: device => forDevice(device) && !(device === "app" && adsense()),
            // As the site shows the place now, with the banner being made.
            items(held, here) {
                const items = held.filter(item => item.dataset.item !== editing);
                if (here) {
                    const mine = [groups.indexOf(chosen()), Number(form.elements.sortOrder.value) || 0, Number(editing ?? Infinity)];
                    const next = items.findIndex(item => before(mine, order.get(item.dataset.item) ?? mine));
                    items.splice(next < 0 ? items.length : next, 0, draft());
                }
                return items;
            },
            note: device => !forDevice(device) ? `보일 기기를 ${device === "pc" ? "모바일" : "PC"}로 골라서 이 화면에는 나오지 않습니다.`
                : device === "app" && adsense() ? "앱에는 애드센스 배너가 나오지 않습니다."
                : chosen().dataset.active !== "true" ? "비활성 그룹이라 저장해도 사이트에 나오지 않습니다."
                : null
        });

        for (const field of [form.elements.sortOrder, ...form.elements.type, ...form.elements.device]) {
            field.addEventListener("input", map.paint);
        }
        // Told once the upload is done, without an event.
        new MutationObserver(map.paint).observe(image, { attributes: true, attributeFilter: ["src", "hidden"] });

        return {
            open(id) {
                editing = id;
                map.open();
            }
        };
    }

    window.bannerPlaces = { start };
})();
