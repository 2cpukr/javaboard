"use strict";

// The banner form's places (admin/banners.html): the first one pressed on the map (place-map.js) chooses a group that shows
// there; after that a place of another group is offered, to be added to the chosen group or to change to the other one. The
// banner being made is drawn in every place of its group, and what saving does is told above the button: when and where it
// will show, what keeps it from being seen, and what else is booked there meanwhile (banner-booking.js). The banner is not
// saved here; a place no group shows in can be given to the chosen group, or a new one, at once.
// bannerPlaces.start(dialog, form) returns { period, take(page), open(id), saved(id) }: take(page) puts the groups and
// banners of the page as the server has it now in the form, before it is filled; period is the form's days
// (common-ui/period.js), filled before open(id) is called (id: the banner, null for a new one); saved(id) once it was saved
// and the form stays open.
(() => {
    function start(dialog, form) {
        const image = document.querySelector("#image-preview");
        const list = form.elements.groupId;
        const line = form.querySelector("[data-says]");
        const shareNote = document.querySelector("#share-note");
        const shareHint = shareNote.textContent;
        const groups = () => [...list.options];
        let banners = [];
        let editing = null;
        let settled = false; // Whether a group was chosen: a new banner's is only the first in the list until then.
        let pressed = null; // { slot, group }: the pressed place the chosen group is not in, and a group that is, if any.
        const addPlace = dialog.querySelector("#place-add");
        const addGroup = dialog.querySelector("#place-group");
        const groupsApi = window.adminApi.client("../api/admin/banner-groups");

        const chosen = () => list.selectedOptions[0];
        const groupOf = id => groups().find(group => group.value === id);
        const slotsOf = group => group.dataset.slots.split(",");
        const adsense = () => form.elements.type.value !== "IMAGE";
        const period = window.adminPeriod.start(form, () => {
            tell();
            map.paint();
        });

        // Where the chosen group's banners show, each as the server describes it (place-map.js).
        const places = () => slotsOf(chosen()).map(slot => ({ ...map.place(slot), slot, turns: map.place(slot).turns === "true" }));
        const labels = some => some.map(place => place.label).join(", ");

        // Whether the group's banners show in the place; one between the home page's boxes is its group's alone.
        const holds = ({ slot }, group) => slotsOf(group).includes(slot) && (slot !== "HOME_COLUMN" || group === chosen());

        // Where a banner stands in the site's order: its group's number and age, then its own.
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

        // The groups that show in a place on the map, those switched on first.
        const groupsIn = place => groups().filter(group => slotsOf(group).some(slot => map.holds(place, slot, group.dataset.code)))
            .sort((one, other) => (other.dataset.active === "true") - (one.dataset.active === "true"));

        const forDevice = device => form.elements.device.value === "ALL"
            || (form.elements.device.value === "PC") === (device === "pc");

        const map = window.placeMap.start(dialog, {
            fields: [list],
            slots: () => slotsOf(chosen()),
            code: () => chosen().dataset.code,
            nameOf: code => groups().find(group => group.dataset.code === code)?.dataset.name,
            pick(place) {
                const here = groupsIn(place);
                if (here.length && !here.includes(chosen()) && !settled) {
                    list.value = here[0].value;
                }
                return here.includes(chosen());
            },
            // The chosen group is not there: it can be, or the banner goes to the group that is, or to a new one.
            offer(place) {
                const { slot } = place.dataset;
                const [group] = groupsIn(place);
                pressed = { slot, group };
                const { label, turns } = map.place(slot);
                const mine = chosen().dataset.name;
                // Between the home page's boxes a place is its group's alone.
                addPlace.hidden = slot === "HOME_COLUMN";
                addPlace.textContent = `'${mine}' 그룹에 이 자리 더하기`;
                addGroup.textContent = group ? `'${group.dataset.name}' 그룹으로 바꾸기` : "새 그룹 만들기";
                if (addPlace.hidden) {
                    return group ? `이 자리는 '${group.dataset.name}' 그룹만 씁니다. 지금 그룹은 '${mine}'입니다.`
                        : "이 자리를 쓰는 배너 그룹이 없습니다.";
                }
                const also = banners.filter(banner => banner.groupId === list.value && banner.id !== editing).length;
                return [
                    group ? `'${label}'은(는) '${group.dataset.name}' 그룹의 자리입니다. 더하면 두 그룹의 배너가 ${turns === "true" ? "번갈아 나옵니다" : "함께 있고 맨 앞 하나만 나옵니다"}.`
                        : `'${label}' 자리에는 배너 그룹이 없습니다. 어떻게 할까요?`,
                    also && `더하면 '${mine}' 그룹의 다른 배너 ${also}개도 함께 나옵니다.`
                ].filter(Boolean).join(" ");
            },
            draws: device => forDevice(device) && !(device === "app" && adsense()),
            // A place shows one banner at a time: the one being made, in its own.
            items: (held, here) => here ? [draft()] : held.filter(item => item.dataset.item.split("-")[0] !== editing),
            note(device) {
                const [place, ahead] = booked().map(([one, { ahead }]) => [one, ahead(device === "pc" ? "PC" : "MOBILE")])
                    .find(([, front]) => front) ?? [];
                return period.never() ?? never()
                    ?? (!forDevice(device) ? `보일 기기를 ${device === "pc" ? "모바일" : "PC"}로 골라서 이 화면에는 나오지 않습니다.`
                    : device === "app" && adsense() ? "앱에는 애드센스 배너가 나오지 않습니다."
                    : ahead ? `${place.label}에는 겹치는 동안 앞에 있는 '${ahead.name}' 배너가 나오고 이 배너는 가려집니다. 정렬 순서를 더 작게 하거나, 배너 위치 관리에서 '번갈아 하나씩'을 고르세요.`
                    : !period.begun() ? `${window.adminPeriod.words.day(period.startsAt(), period.now())}부터 나옵니다.`
                    : null);
            },
            measured: tellSize
        });

        // Why a place shows the banner on no screen, or null; the same words for every such place, told of all together.
        const NEVER = {
            off: names => `꺼 둔 위치라 저장해도 보이지 않습니다. 배너 위치 관리에서 '${names}' 위치를 켜세요.`,
            unplaced: () => "이 그룹은 아직 첫 화면에 자리가 없어 저장해도 보이지 않습니다. 배너 그룹 수정 창에서 자리를 고르세요.",
            noPhone: names => `모바일 화면에는 '${names}' 위치가 없어 저장해도 보이지 않습니다.`
        };
        const hidden = place => place.off === "true" ? "off"
            : place.slot === "HOME_COLUMN" && chosen().dataset.placed !== "true" ? "unplaced"
            : form.elements.device.value === "MOBILE" && place.phone !== "true" ? "noPhone" : null;

        // Why none of the places shows it, or null.
        function never() {
            const here = places();
            if (chosen().dataset.active !== "true") {
                return "꺼 둔 배너 그룹이라 저장해도 보이지 않습니다.";
            }
            const why = new Set(here.map(hidden));
            return why.has(null) ? null : why.size === 1 ? NEVER[[...why][0]](labels(here))
                : "고른 위치가 꺼져 있거나 이 기기에 없어 저장해도 보이지 않습니다. 배너 위치 관리에서 위치를 켜세요.";
        }

        // For each place that shows the banner, the others that show or are to show there, in its order, and what they mean
        // for this one's days: [[place, bannerBooking.of(...)]].
        function booked() {
            const { of, FOREVER } = window.bannerBooking;
            const { elements: { device, type, share, sortOrder } } = form;
            const now = period.now();
            const mine = { from: period.begun() ? now : period.startsAt(), to: period.endsAt() ?? FOREVER,
                device: device.value, type: type.value, share: Math.max(0, Number(share.value) || 0) };
            const mineStands = standing({ groupId: list.value, sortOrder: sortOrder.value, id: editing ?? Infinity });
            const others = place => mine.from >= mine.to ? [] : banners.filter(({ id, status, groupId }) => {
                const group = groupOf(groupId);
                return id !== editing && ["LIVE", "SCHEDULED"].includes(status) && group && holds(place, group);
            }).sort((one, other) => before(standing(one), standing(other)) ? -1 : 1).map(banner => ({
                name: banner.name, from: banner.startsAt || "", to: banner.endsAt || FOREVER,
                device: banner.device, type: banner.type, share: Number(banner.share),
                scheduled: banner.status === "SCHEDULED", first: before(standing(banner), mineStands)
            }));
            return places().filter(place => !hidden(place)).map(place =>
                [place, of(mine, others(place), { turns: place.turns, phones: place.phone === "true", now })]);
        }

        // [[place, text]] as lines, each text once: with its places' names unless it is true of them all.
        function lines(told) {
            const byText = new Map();
            told.forEach(([place, text]) => byText.set(text, [...byText.get(text) ?? [], place]));
            return [...byText].filter(([text]) => text)
                .map(([text, here]) => byText.size > 1 ? `${labels(here)}: ${text}` : text);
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
                    ...fixed ? ["머리글 칸은 그 비율의 그림이 아니면 옆이 빕니다."] : []].join("\n");
        }

        // What saving does; the fields for how the places show several banners, and how often each shows meanwhile.
        function tell() {
            const here = places();
            document.querySelector("#order-field").hidden = here.every(place => place.turns);
            document.querySelector("#share-field").hidden = !here.some(place => place.turns);
            const known = !Object.keys(period.problems()).length && !period.never();
            const plans = known ? booked() : [];
            shareNote.textContent = lines(plans.filter(([place]) => place.turns).map(([place, { shares }]) => [place, shares])).join("\n") || shareHint;
            const shown = here.filter(place => !hidden(place));
            const left = here.filter(place => ["off", "unplaced"].includes(hidden(place)));
            const only = { PC: "(PC에만)", MOBILE: "(모바일에만)" }[form.elements.device.value] ?? "";
            window.adminPeriod.say(line, period, {
                where: `${labels(shown)}에 나옵니다${only}.`, never: never(),
                also: [...lines(plans.map(([place, plan]) => [place, plan.line])),
                    ...left.length ? [`${labels(left)}에는 나오지 않습니다(꺼 둔 위치이거나 첫 화면에 자리가 없음).`] : []],
                saved: window.adminDialogs.saved(dialog)
            });
        }

        list.addEventListener("change", () => {
            settled = true;
            tell();
        });
        // The days tell by themselves, once one is written in full (period.js).
        form.addEventListener("input", event => event.target.closest("[data-period]") || tell());
        for (const field of [form.elements.sortOrder, form.elements.active, ...form.elements.type, ...form.elements.device]) {
            field.addEventListener("input", map.paint);
        }
        // A picture is there once its upload is done, without an event.
        new MutationObserver(() => {
            window.adminDialogs.tell(dialog);
            tell();
            map.paint();
        }).observe(image, { attributes: true, attributeFilter: ["src", "hidden"] });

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
            () => groupsApi(`${encodeURIComponent(list.value)}/slots/${pressed.slot}`, { method: "PUT" }),
            group => `'${group.name}' 그룹에 '${map.place(pressed.slot).label}' 자리를 더했습니다.`));
        addGroup.addEventListener("click", () => {
            const { slot, group } = pressed;
            if (group) {
                list.value = group.value;
                list.dispatchEvent(new Event("change", { bubbles: true }));
                return;
            }
            fill(() => groupsApi("", { method: "POST", json: { name: map.place(slot).label, slots: [slot], sortOrder: 0, active: true } }),
                made => `배너 그룹 '${made.name}'을(를) 만들었습니다.`);
        });

        const groupsOn = page => page?.querySelector("#banner-form select[name=groupId]");

        // Groups made or changed here or in another tab are in the list once the administrator is back; what
        // was filled in stays.
        async function readGroups(wanted = list.value) {
            const fresh = groupsOn(await window.adminApi.pageNow());
            if (!fresh?.options.length || !dialog.open || fresh.innerHTML === list.innerHTML) {
                return;
            }
            list.replaceChildren(...fresh.options);
            list.value = wanted;
            if (!chosen()) {
                list.selectedIndex = 0;
            }
            window.adminDialogs.tell(dialog); // Another group may be chosen now.
            tell();
            map.reload();
        }

        document.addEventListener("visibilitychange", () => document.visibilityState === "visible" && dialog.open && readGroups());

        return {
            period,
            take(page) {
                list.replaceChildren(...groupsOn(page).cloneNode(true).options);
                list.selectedIndex = 0; // Taken out of their own list one after another, the last one was left chosen.
                banners = [...page.querySelectorAll(".edit-banner")].map(({ dataset }) => dataset);
            },
            open(id) {
                editing = id;
                settled = Boolean(id);
                tell();
                map.open();
            },
            saved(id) {
                editing = String(id);
                tell();
            }
        };
    }

    window.bannerPlaces = { start };
})();
