"use strict";

// The banner form's preview (admin/banners.html): pressing a place on the map (place-map.js) chooses a group that shows
// there, and the banner being made is drawn in the chosen group's place, with what keeps it from being seen there told below
// (another banner in front, its period, its devices). Nothing is saved here.
// bannerPlaces.start(dialog, form) returns { open(id) }, called when the form is filled (id: the banner, null for a new one).
(() => {
    function start(dialog, form) {
        const image = document.querySelector("#image-preview");
        const list = form.elements.groupId;
        const groups = () => [...list.options];
        const banners = new Map([...document.querySelectorAll(".edit-banner")].map(({ dataset }) => [dataset.id, dataset]));
        let editing = null;

        const chosen = () => list.selectedOptions[0];
        const adsense = () => form.elements.type.value !== "IMAGE";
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
            note: device => !form.elements.active.checked ? "활성을 해제해서 저장해도 나오지 않습니다."
                : form.elements.endsAt.value && form.elements.endsAt.value <= now() ? "게시 기간이 끝나서 저장해도 나오지 않습니다."
                : !forDevice(device) ? `보일 기기를 ${device === "pc" ? "모바일" : "PC"}로 골라서 이 화면에는 나오지 않습니다.`
                : device === "app" && adsense() ? "앱에는 애드센스 배너가 나오지 않습니다."
                : chosen().dataset.active !== "true" ? "비활성 그룹이라 저장해도 사이트에 나오지 않습니다."
                : inFront(device) ? `앞에 있는 '${inFront(device).name}' 배너가 나오고 이 배너는 가려집니다. 정렬 순서를 더 작게 하거나, 배너 위치 관리에서 '번갈아 하나씩'을 고르세요.`
                : form.elements.startsAt.value > now() ? `${form.elements.startsAt.value.replace("T", " ")}부터 나옵니다.`
                : null,
            measured: tellSize
        });

        // The same clock as the period's fields: the site's, not this computer's.
        const opened = Date.now();
        const now = () => {
            const at = new Date(`${form.dataset.now}Z`);
            return new Date(at.getTime() + Date.now() - opened).toISOString().slice(0, 16);
        };

        const turns = () => map.place(chosen().dataset.slot).turns === "true";
        const showsOn = (banner, device) => banner.device === "ALL" || (banner.device === "PC") === (device === "pc");

        // The other banners shown now in the chosen place, in its order.
        function others() {
            const { slot, code } = chosen().dataset;
            return [...banners.values()].filter(banner => {
                const group = groups().find(one => one.value === banner.groupId)?.dataset;
                return banner.id !== editing && banner.status === "LIVE" && group?.slot === slot
                    && (slot !== "HOME_COLUMN" || group.code === code);
            }).sort((one, other) => before(standing(one), standing(other)) ? -1 : 1);
        }

        // The banner that shows on the device instead of this one, where the first one stays.
        function inFront(device) {
            const mine = standing({ groupId: list.value, sortOrder: form.elements.sortOrder.value, id: editing ?? Infinity });
            return turns() ? null : others().find(banner => showsOn(banner, device) && before(standing(banner), mine)
                && (banner.type === "IMAGE" || adsense()));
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

        // The field for how this place shows several banners, and how often each shows as it is filled in.
        function tellPlace() {
            document.querySelector("#order-field").hidden = turns();
            document.querySelector("#share-field").hidden = !turns();
            const mine = Math.max(0, Number(form.elements.share.value) || 0);
            const rest = others();
            const all = rest.reduce((sum, banner) => sum + Number(banner.share), mine);
            const part = share => `${Math.round(100 * share / (all || 1))}%`;
            document.querySelector("#share-note").textContent = rest.length
                ? `번갈아 하나씩 나옵니다. 지금 이 배너 ${part(mine)}, ${rest.map(banner => `${banner.name} ${part(banner.share)}`).join(", ")}`
                : "이 자리에 다른 배너가 없어 늘 이 배너가 나옵니다. 배너가 더 생기면 이 비율로 번갈아 나옵니다.";
        }

        list.addEventListener("change", tellPlace);
        form.elements.share.addEventListener("input", tellPlace);
        for (const field of [form.elements.sortOrder, form.elements.active, form.elements.startsAt, form.elements.endsAt, ...form.elements.type, ...form.elements.device]) {
            field.addEventListener("input", map.paint);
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
            map.reload();
        }

        document.addEventListener("visibilitychange", () => document.visibilityState === "visible" && dialog.open && readGroups());

        return {
            open(id) {
                editing = id;
                tellPlace();
                map.open();
            }
        };
    }

    window.bannerPlaces = { start };
})();
