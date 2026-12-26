"use strict";

// The banner form's place (admin/banners.html): pressing one on the map (place-map.js) chooses a group that shows there, the
// banner being made is drawn in it, and what saving does is told above the button: when and where it will show, what keeps
// it from being seen, and what else is booked there meanwhile (banner-booking.js). Nothing is saved here.
// bannerPlaces.start(dialog, form) returns { period, open(id) }: the form's days (common-ui/period.js), filled before
// open(id) is called (id: the banner, null for a new one).
(() => {
    function start(dialog, form) {
        const image = document.querySelector("#image-preview");
        const list = form.elements.groupId;
        const line = form.querySelector("[data-says]");
        const shareNote = document.querySelector("#share-note");
        const shareHint = shareNote.textContent;
        const groups = () => [...list.options];
        const banners = [...document.querySelectorAll(".edit-banner")].map(({ dataset }) => dataset);
        let editing = null;

        const chosen = () => list.selectedOptions[0];
        const adsense = () => form.elements.type.value !== "IMAGE";
        const period = window.adminPeriod.start(form, () => {
            tell();
            map.paint();
        });

        // Where the chosen group's banners show, each as the server describes it (place-map.js).
        const places = () => [chosen()].map(({ dataset: { slot, code } }) => ({ slot, code, ...map.place(slot) }));

        const holds = (place, group) => map.holds({ dataset: { slot: place.slot, group: place.code } }, group.slot, group.code);

        // Where a banner stands in the site's order: its group's place in the list, its own number, its age.
        const standing = ({ groupId, sortOrder, id }) =>
            [groups().findIndex(group => group.value === groupId), Number(sortOrder), Number(id)];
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
            fields: [list],
            slot: () => chosen().dataset.slot,
            code: () => chosen().dataset.code,
            nameOf: code => groups().find(group => group.dataset.code === code)?.dataset.name,
            pick(place) {
                const here = groups().filter(group => map.holds(place, group.dataset.slot, group.dataset.code));
                if (here.length) {
                    list.value = (here.find(group => group.dataset.active === "true") ?? here[0]).value;
                }
                return here.length > 0;
            },
            draws: device => forDevice(device) && !(device === "app" && adsense()),
            // A place shows one banner at a time: the one being made, in its own.
            items: (held, here) => here ? [draft()] : held.filter(item => item.dataset.item !== editing),
            note(device) {
                const ahead = booked().ahead(device === "pc" ? "PC" : "MOBILE");
                return period.never() ?? never()
                    ?? (!forDevice(device) ? `보일 기기를 ${device === "pc" ? "모바일" : "PC"}로 골라서 이 화면에는 나오지 않습니다.`
                    : device === "app" && adsense() ? "앱에는 애드센스 배너가 나오지 않습니다."
                    : ahead ? `겹치는 동안 앞에 있는 '${ahead.name}' 배너가 나오고 이 배너는 가려집니다. 정렬 순서를 더 작게 하거나, 배너 위치 관리에서 '번갈아 하나씩'을 고르세요.`
                    : !period.begun() ? `${window.adminPeriod.words.day(period.startsAt(), period.now())}부터 나옵니다.`
                    : null);
            },
            measured: tellSize
        });

        // Why the place shows it on no screen, or null.
        function never() {
            const { active, placed } = chosen().dataset;
            const here = places();
            const names = here.map(place => place.label).join(", ");
            return active !== "true" ? "꺼 둔 배너 그룹이라 저장해도 보이지 않습니다."
                : here.every(place => place.off === "true") ? `꺼 둔 위치라 저장해도 보이지 않습니다. 배너 위치 관리에서 '${names}' 위치를 켜세요.`
                : placed !== "true" ? "이 그룹은 아직 첫 화면에 자리가 없어 저장해도 보이지 않습니다. 배너 그룹 수정 창에서 자리를 고르세요."
                : form.elements.device.value === "MOBILE" && here.every(place => place.phones !== "true")
                    ? `모바일 화면에는 '${names}' 위치가 없어 저장해도 보이지 않습니다.`
                : null;
        }

        // The others of the chosen place that show or are to show, in its order, and what they mean for this one's days.
        function booked() {
            const { of, FOREVER } = window.bannerBooking;
            const { elements: { device, type, share, sortOrder } } = form;
            const here = places();
            const now = period.now();
            const mine = { from: period.begun() ? now : period.startsAt(), to: period.endsAt() ?? FOREVER,
                device: device.value, type: type.value, share: Math.max(0, Number(share.value) || 0) };
            const mineStands = standing({ groupId: list.value, sortOrder: sortOrder.value, id: editing ?? Infinity });
            const others = mine.from >= mine.to ? [] : banners.filter(({ id, status, groupId }) => {
                const group = groups().find(one => one.value === groupId)?.dataset;
                return id !== editing && ["LIVE", "SCHEDULED"].includes(status) && group && here.some(place => holds(place, group));
            }).sort((one, other) => before(standing(one), standing(other)) ? -1 : 1).map(banner => ({
                name: banner.name, from: banner.startsAt || "", to: banner.endsAt || FOREVER,
                device: banner.device, type: banner.type, share: Number(banner.share),
                scheduled: banner.status === "SCHEDULED", first: before(standing(banner), mineStands)
            }));
            return of(mine, others, { turns: here[0].turns === "true", phones: here[0].phones === "true", now });
        }

        // The size an image is shown at: the header's boxes have a fixed one, the other places the width the site gives them.
        const widths = new Map();
        function tellSize(width) {
            const { slot, code } = chosen().dataset;
            const key = `${slot} ${code}`;
            if (width) {
                widths.set(key, width);
            }
            const known = widths.get(key);
            const size = map.place(slot).size || (known && `가로 ${known}px(선명하게는 ${2 * known}px), 높이는 자유`);
            document.querySelector("#image-size").textContent = size ? `권장 크기: ${size}` : "";
        }

        // What saving does; the field for how this place shows several banners, and how often each shows meanwhile.
        function tell() {
            const here = places();
            const turns = here[0].turns === "true";
            document.querySelector("#order-field").hidden = turns;
            document.querySelector("#share-field").hidden = !turns;
            const known = !Object.keys(period.problems()).length && !period.never();
            const { line: also, shares } = known ? booked() : { line: null, shares: "" };
            shareNote.textContent = shares || shareHint;
            const only = { PC: "(PC에만)", MOBILE: "(모바일에만)" }[form.elements.device.value] ?? "";
            window.adminPeriod.say(line, period, {
                where: `${here.map(place => place.label).join(", ")}에 나옵니다${only}.`, never: never(), also
            });
        }

        list.addEventListener("change", tell);
        form.elements.share.addEventListener("input", tell);
        for (const field of [form.elements.sortOrder, form.elements.active, ...form.elements.type, ...form.elements.device]) {
            field.addEventListener("input", () => {
                tell();
                map.paint();
            });
        }
        // Told once the upload is done, without an event.
        new MutationObserver(map.paint).observe(image, { attributes: true, attributeFilter: ["src", "hidden"] });

        // Groups made or changed in another tab (배너 그룹 만들기) are in the list once the administrator is back; what
        // was filled in stays.
        async function readGroups() {
            const page = await fetch(window.location.href, { headers: { Accept: "text/html" } })
                .then(response => response.ok ? response.text() : "").catch(() => "");
            const fresh = new DOMParser().parseFromString(page, "text/html").querySelector("#banner-form select[name=groupId]");
            if (!fresh?.options.length || !dialog.open || fresh.innerHTML === list.innerHTML) {
                return;
            }
            const kept = list.value;
            list.replaceChildren(...fresh.options);
            list.value = kept;
            if (!chosen()) {
                list.selectedIndex = 0;
            }
            tell();
            map.reload();
        }

        document.addEventListener("visibilitychange", () => document.visibilityState === "visible" && dialog.open && readGroups());

        return {
            period,
            open(id) {
                editing = id;
                tell();
                map.open();
            }
        };
    }

    window.bannerPlaces = { start };
})();
