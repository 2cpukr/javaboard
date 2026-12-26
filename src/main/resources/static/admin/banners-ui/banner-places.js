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
        let empty = null; // The pressed slot no group shows in.
        const addPlace = dialog.querySelector("#place-add");
        const addGroup = dialog.querySelector("#place-group");
        const groupsApi = window.adminApi.client("../api/admin/banner-groups");

        const chosen = () => list.selectedOptions[0];
        const groupOf = id => groups().find(group => group.value === id);
        const slotsOf = group => group.dataset.slots.split(",");
        const adsense = () => form.elements.type.value !== "IMAGE";
        // Where a banner stands in the site's order: its group's place in the list, its own number, its age.
        const standing = ({ groupId, sortOrder, id }) =>
            [Number(groupOf(groupId)?.dataset.sortOrder), Number(groupId), Number(sortOrder), Number(id)];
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
            slots: () => slotsOf(chosen()),
            code: () => chosen().dataset.code,
            nameOf: code => groups().find(group => group.dataset.code === code)?.dataset.name,
            pick(place) {
                const here = groups().filter(group => slotsOf(group).some(slot => map.holds(place, slot, group.dataset.code)));
                if (here.length && !here.includes(chosen())) {
                    list.value = (here.find(group => group.dataset.active === "true") ?? here[0]).value;
                }
                return here.length > 0;
            },
            // Nothing shows there yet: the chosen group can, or a new one of its own.
            empty(place) {
                empty = place.dataset.slot;
                const also = [...banners.values()].filter(banner => banner.groupId === list.value && banner.id !== editing).length;
                addPlace.textContent = `'${chosen().dataset.name}' 그룹에 이 자리 더하기`;
                return `'${map.place(empty).label}' 자리에는 배너 그룹이 없습니다. 어떻게 할까요?${
                    also ? ` 더하면 '${chosen().dataset.name}' 그룹의 다른 배너 ${also}개도 함께 나옵니다.` : ""}`;
            },
            draws: device => forDevice(device) && !(device === "app" && adsense()),
            // A place shows one banner at a time: the one being made, in its own.
            items: (held, here) => here ? [draft()] : held.filter(item => item.dataset.item.split("-")[0] !== editing),
            note: device => !form.elements.active.checked ? "활성을 해제해서 저장해도 나오지 않습니다."
                : form.elements.endsAt.value && form.elements.endsAt.value <= now() ? "게시 기간이 끝나서 저장해도 나오지 않습니다."
                : !forDevice(device) ? `보일 기기를 ${device === "pc" ? "모바일" : "PC"}로 골라서 이 화면에는 나오지 않습니다.`
                : device === "app" && adsense() ? "앱에는 애드센스 배너가 나오지 않습니다."
                : chosen().dataset.active !== "true" ? "비활성 그룹이라 저장해도 사이트에 나오지 않습니다."
                : inFront(device) ? `${inFront(device).place}에는 앞에 있는 '${inFront(device).name}' 배너가 나오고 이 배너는 가려집니다. 정렬 순서를 더 작게 하거나, 배너 위치 관리에서 '번갈아 하나씩'을 고르세요.`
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

        const turns = slot => map.place(slot).turns === "true";
        const showsOn = (banner, device) => banner.device === "ALL" || (banner.device === "PC") === (device === "pc");

        // The other banners shown now in the slot of the chosen group, in its order.
        function others(slot) {
            return [...banners.values()].filter(banner => {
                const group = groupOf(banner.groupId);
                return banner.id !== editing && banner.status === "LIVE" && group && slotsOf(group).includes(slot)
                    && (slot !== "HOME_COLUMN" || group === chosen());
            }).sort((one, other) => before(standing(one), standing(other)) ? -1 : 1);
        }

        // The first place where another banner shows on the device instead of this one ({ place, name }): the first one stays there.
        function inFront(device) {
            const mine = standing({ groupId: list.value, sortOrder: form.elements.sortOrder.value, id: editing ?? Infinity });
            return slotsOf(chosen()).filter(slot => !turns(slot)).map(slot => ({ place: map.place(slot).label,
                name: others(slot).find(banner => showsOn(banner, device) && before(standing(banner), mine)
                    && (banner.type === "IMAGE" || adsense()))?.name })).find(({ name }) => name);
        }

        // The size an image is shown at in each place: the header's boxes have a fixed one, the other places the width the
        // site gives them (known once a page with the place was shown).
        const widths = new Map();
        function tellSize(shown) {
            const { code } = chosen().dataset;
            const slots = slotsOf(chosen());
            for (const slot of new Set(shown.map(([name]) => name))) {
                const all = shown.filter(([name]) => name === slot).map(([, width]) => width);
                widths.set(`${slot} ${code}`, [...new Set([Math.max(...all), Math.min(...all)])]);
            }
            const sizes = slots.map(slot => {
                const width = widths.get(`${slot} ${code}`);
                return [map.place(slot).label, map.place(slot).size || (width ? `가로 ${width.join("px 또는 ")}px(선명하게는 ${2 * width[0]}px), 높이는 자유` : "그 화면을 누르면 나옵니다")];
            });
            const fixed = slots.some(slot => map.place(slot).size);
            document.querySelector("#image-size").textContent = sizes.length === 1 ? `권장 크기: ${sizes[0][1]}`
                : ["권장 크기", ...sizes.map(([place, size]) => `· ${place}: ${size}`),
                    ...fixed && sizes.length > 1 ? ["머리글 칸은 그 비율의 그림이 아니면 옆이 빕니다."] : []].join("\n");
        }

        // The fields for how the group's places show several banners, and how often each shows as it is filled in.
        function tellPlace() {
            const turning = slotsOf(chosen()).filter(turns);
            document.querySelector("#order-field").hidden = turning.length === slotsOf(chosen()).length;
            document.querySelector("#share-field").hidden = !turning.length;
            const mine = Math.max(0, Number(form.elements.share.value) || 0);
            const told = new Map(); // Places by what is told about them.
            for (const slot of turning) {
                const rest = others(slot);
                const all = rest.reduce((sum, banner) => sum + Number(banner.share), mine);
                const part = share => `${Math.round(100 * share / (all || 1))}%`;
                const text = rest.length ? `번갈아 하나씩 나옵니다. 지금 이 배너 ${part(mine)}, ${rest.map(banner => `${banner.name} ${part(banner.share)}`).join(", ")}`
                    : "이 자리에 다른 배너가 없어 늘 이 배너가 나옵니다. 배너가 더 생기면 이 비율로 번갈아 나옵니다.";
                told.set(text, [...told.get(text) ?? [], map.place(slot).label]);
            }
            document.querySelector("#share-note").textContent = [...told].map(([text, places]) =>
                told.size > 1 ? `${places.join(", ")}: ${text}` : text).join("\n");
        }

        list.addEventListener("change", tellPlace);
        form.elements.share.addEventListener("input", tellPlace);
        for (const field of [form.elements.sortOrder, form.elements.active, form.elements.startsAt, form.elements.endsAt, ...form.elements.type, ...form.elements.device]) {
            field.addEventListener("input", map.paint);
        }
        // Told once the upload is done, without an event.
        new MutationObserver(map.paint).observe(image, { attributes: true, attributeFilter: ["src", "hidden"] });

        // The group is changed or made at once; the banner stays in the form until it is saved.
        async function fill(send, done) {
            addPlace.disabled = addGroup.disabled = true;
            try {
                const group = await send();
                await readGroups(String(group.id));
                window.adminNotice.show(done(group));
            } catch (error) {
                dialog.querySelector("#banner-preview-status").textContent = `바꾸지 못했습니다. ${error.message}`;
            } finally {
                addPlace.disabled = addGroup.disabled = false;
            }
        }

        addPlace.addEventListener("click", () => fill(
            () => groupsApi(`${encodeURIComponent(list.value)}/slots/${empty}`, { method: "PUT" }),
            group => `'${group.name}' 그룹에 '${map.place(empty).label}' 자리를 더했습니다.`));
        addGroup.addEventListener("click", () => fill(
            () => groupsApi("", { method: "POST", json: { name: map.place(empty).label, slots: [empty], sortOrder: 0, active: true } }),
            group => `배너 그룹 '${group.name}'을(를) 만들었습니다.`));

        // Groups made or changed here or in another tab are in the list once the administrator is back; what
        // was filled in stays.
        async function readGroups(wanted = list.value) {
            const page = await fetch(window.location.href, { headers: { Accept: "text/html" } })
                .then(response => response.ok ? response.text() : "").catch(() => "");
            const fresh = new DOMParser().parseFromString(page, "text/html").querySelector("#banner-form select[name=groupId]");
            if (!fresh?.options.length || !dialog.open || fresh.innerHTML === list.innerHTML) {
                return;
            }
            list.replaceChildren(...fresh.options);
            list.value = wanted;
            if (!chosen()) {
                list.selectedIndex = 0;
            }
            tellPlace();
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
