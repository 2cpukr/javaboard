"use strict";

// The banner form's places (admin/banners.html): the first one pressed on the map (place-map.js) chooses the group that shows
// there on that device; after that a place of another group is offered to change to that one, as a place is one group's
// alone, and a place no group shows in can be given to the chosen group, or a new one, at once. A banner shows where its
// group is put on a device, if it is for that device itself (보일 기기). The banner being made is drawn in every place of
// its group, and what saving does is told above the button: when and where it will show, what keeps it from being seen, and
// what else is booked there meanwhile (banner-booking.js). The banner is not saved here.
// bannerPlaces.start(dialog, form) returns { period, take(page), open(id), saved(id) }: take(page) puts the groups and
// banners of the page as the server has it now in the form, before it is filled; period is the form's days
// (common-ui/period.js), filled before open(id) is called (id: the banner, null for a new one); saved(id) once it was saved
// and the form stays open.
(() => {
    const COLUMN = "HOME_COLUMN";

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
        let pressed = null; // { slot, device, group }: the pressed place the chosen group is not in, and a group that is, if any.
        const addPlace = dialog.querySelector("#place-add");
        const addGroup = dialog.querySelector("#place-group");
        const groupsApi = window.adminApi.client("../api/admin/banner-groups");

        const chosen = () => list.selectedOptions[0];
        const groupOf = id => groups().find(group => group.value === id);
        const { SCREENS } = window.placeMap;
        const devices = Object.keys(SCREENS);
        const named = some => some.map(device => SCREENS[device]).join("·");
        // The devices the group is put in the slot for, and the slots it is put in (on one device, or on any); a group may be in none.
        const spotsOf = ({ dataset }) => dataset.places ? dataset.places.split(",") : [];
        const devicesOf = (group, slot) => devices.filter(device => spotsOf(group).includes(`${slot}:${device.toUpperCase()}`));
        const slotsOf = (group, device) => [...new Set(spotsOf(group).map(spot => spot.split(":"))
            .filter(([, screen]) => !device || screen === device.toUpperCase()).map(([slot]) => slot))];
        const adsense = () => form.elements.type.value !== "IMAGE";
        const isFor = (banner, device) => banner.device === "ALL" || (banner.device === "PC") === (device === "pc");
        // The devices that show such a banner of the group in the slot: the app has no AdSense units, and between the home
        // page's boxes the group has to have a place there.
        const showing = (group, slot, banner) => devicesOf(group, slot).filter(device => isFor(banner, device)
            && !(device === "app" && banner.type !== "IMAGE")
            && !(slot === COLUMN && group.dataset.unplaced.split(",").includes(device.toUpperCase())));
        const kind = () => ({ device: form.elements.device.value, type: form.elements.type.value });
        const period = window.adminPeriod.start(form, () => {
            tell();
            map.paint();
        });

        // Where the chosen group's banners show, each as the server describes it (place-map.js), with the devices that show this one.
        const places = () => slotsOf(chosen()).map(slot => ({ ...map.place(slot), slot, turns: map.place(slot).turns === "true",
            devices: showing(chosen(), slot, kind()) }));
        const labels = some => some.map(place => place.label).join(", ");
        // Those devices by name, when others have the place too.
        const only = place => place.devices.length === devices.filter(device => device === "pc" || place[device] === "true").length
            ? "" : named(place.devices);

        // Where a banner stands in the site's order: its group's age, then its own number and age.
        const standing = ({ groupId, sortOrder, id }) => [Number(groupId), Number(sortOrder), Number(id)];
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
            picture.className = "block h-auto";
            picture.src = image.src;
            picture.alt = "";
            box.append(picture);
            return box;
        }

        // The groups put in a place on the map, the one showing there first: others are switched off or have other days.
        const STANDS = ["LIVE", "SCHEDULED", "OFF", "ENDED"];
        const groupsIn = (place, device) => groups().filter(group => slotsOf(group, device).some(slot => map.holds(place, slot, group.dataset.code)))
            .sort((one, other) => STANDS.indexOf(one.dataset.status) - STANDS.indexOf(other.dataset.status));
        // The days of something shown, or what is left of them from "from" until "to".
        const within = ({ startsAt, endsAt }, from = "", to = window.bannerBooking.FOREVER) => ({
            from: [startsAt || "", from].sort()[1], to: [endsAt || window.bannerBooking.FOREVER, to].sort()[0] });

        const map = window.placeMap.start(dialog, {
            fields: [list],
            slots: device => slotsOf(chosen(), device),
            code: () => chosen().dataset.code,
            nameOf: code => groups().find(group => group.dataset.code === code)?.dataset.name,
            pick(place, device) {
                const here = groupsIn(place, device);
                if (here.length && !here.includes(chosen()) && !settled) {
                    list.value = here[0].value;
                }
                return here.includes(chosen());
            },
            // The chosen group is not there: the banner goes to the group that is, or that place to the chosen group or a new one.
            offer(place, device) {
                const { slot } = place.dataset;
                const group = groupsIn(place, device).find(({ dataset }) => slot === COLUMN || ["LIVE", "SCHEDULED"].includes(dataset.status));
                pressed = { slot, device, group };
                const { label } = map.place(slot);
                const mine = chosen().dataset.name;
                // A place between the home page's boxes is made in the group's own form.
                addPlace.hidden = Boolean(group) || slot === COLUMN;
                addPlace.textContent = `'${mine}' 그룹에 이 자리 더하기`;
                addGroup.textContent = group ? `'${group.dataset.name}' 그룹으로 바꾸기` : "새 그룹 만들기";
                if (slot === COLUMN) {
                    return group ? `이 자리는 '${group.dataset.name}' 그룹만 씁니다. 지금 그룹은 '${mine}'입니다.`
                        : "이 자리를 쓰는 배너 그룹이 없습니다.";
                }
                if (group) {
                    return `${SCREENS[device]}의 '${label}' 자리는 '${group.dataset.name}' 그룹이 씁니다. 이 배너를 여기에 내려면 그룹을 바꾸세요.`;
                }
                const also = banners.filter(banner => banner.groupId === list.value && banner.id !== editing).length;
                return `${SCREENS[device]}의 '${label}' 자리에는 배너 그룹이 없습니다. 어떻게 할까요?`
                    + (also ? ` 더하면 '${mine}' 그룹의 다른 배너 ${also}개도 함께 나옵니다.` : "");
            },
            draws: device => isFor(kind(), device) && !(device === "app" && adsense()),
            // A place shows one banner at a time: the one being made, in its own.
            items: (held, here) => here ? [draft()] : held.filter(item => item.dataset.item.split("-")[0] !== editing),
            note(device) {
                const [place, ahead] = booked().map(([one, { ahead }]) => [one, ahead(device)])
                    .find(([, front]) => front) ?? [];
                return period.never() ?? never()
                    ?? (!isFor(kind(), device) ? `보일 기기를 ${device === "pc" ? "모바일" : "PC"}로 골라서 이 화면에는 나오지 않습니다.`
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
            elsewhere: () => `보일 기기를 ${kind().device === "PC" ? "PC" : "모바일"}로 골랐는데 이 그룹의 자리는 ${named(devices.filter(device => slotsOf(chosen(), device).length))}에만 있어 저장해도 보이지 않습니다.`,
            noAds: () => "이 그룹의 자리는 앱에만 있는데 앱에는 애드센스 배너가 나오지 않습니다."
        };
        const hidden = ({ off, slot, devices }) => off === "true" ? "off" : devices.length ? null
            : !devicesOf(chosen(), slot).some(device => isFor(kind(), device)) ? "elsewhere"
            : slot === COLUMN ? "unplaced" : "noAds";

        // Why none of the places shows it, or null.
        function never() {
            const here = places();
            if (chosen().dataset.active !== "true") {
                return "꺼 둔 배너 그룹이라 저장해도 보이지 않습니다.";
            }
            if (chosen().dataset.status === "ENDED") {
                return "기간이 끝난 배너 그룹이라 저장해도 보이지 않습니다.";
            }
            const days = groupDays();
            if (days.from >= days.to) {
                return "이 배너 그룹의 기간과 겹치지 않아 저장해도 보이지 않습니다.";
            }
            if (!here.length) {
                return "자리가 없는 배너 그룹이라 저장해도 보이지 않습니다. 배너 그룹 수정 창에서 자리를 고르세요.";
            }
            const why = new Set(here.map(hidden));
            return why.has(null) ? null : why.size === 1 ? NEVER[[...why][0]](labels(here))
                : "고른 위치가 꺼져 있거나 이 기기에 없어 저장해도 보이지 않습니다. 배너 위치 관리에서 위치를 켜세요.";
        }

        // The banner's days from now on that its group shows too.
        function groupDays() {
            const { from, to } = within(chosen().dataset, period.now());
            return within({ startsAt: period.startsAt(), endsAt: period.endsAt() }, from, to);
        }

        // What its group leaves of its days, when that is less; null when not.
        function shortened() {
            const { from, to } = groupDays();
            const { day, last } = window.adminPeriod.words;
            const now = period.now();
            const cut = [from > now && from !== period.startsAt() ? `${day(from, now)}부터` : "",
                to !== (period.endsAt() ?? window.bannerBooking.FOREVER) ? `${last(to, now)}까지` : ""].filter(Boolean);
            return cut.length ? `배너 그룹의 기간 때문에 ${cut.join(" ")}만 나옵니다.` : null;
        }

        // For each place that shows the banner, the others that show or are to show there on its devices, in its order, and what they mean
        // for this one's days: [[place, bannerBooking.of(...)]].
        function booked() {
            const { of } = window.bannerBooking;
            const { elements: { type, share, sortOrder } } = form;
            const now = period.now();
            const mine = { ...groupDays(),
                type: type.value, share: Math.max(0, Number(share.value) || 0) };
            const mineStands = standing({ groupId: list.value, sortOrder: sortOrder.value, id: editing ?? Infinity });
            // One between the home page's boxes is its group's alone.
            const others = ({ slot }) => mine.from >= mine.to ? [] : banners.filter(({ id, status, groupId }) => {
                const group = groupOf(groupId);
                return id !== editing && ["LIVE", "SCHEDULED"].includes(status) && group && (slot !== COLUMN || group === chosen());
            }).sort((one, other) => before(standing(one), standing(other)) ? -1 : 1).map(banner => ({ banner, days: within(banner, ...Object.values(within(groupOf(banner.groupId).dataset))) }))
                .filter(({ days }) => days.from < days.to).map(({ banner, days }) => ({
                name: banner.name, ...days,
                devices: showing(groupOf(banner.groupId), slot, banner), type: banner.type, share: Number(banner.share),
                scheduled: banner.status === "SCHEDULED", first: before(standing(banner), mineStands)
            }));
            return places().filter(place => !hidden(place)).map(place =>
                [place, of({ ...mine, devices: place.devices }, others(place), { turns: place.turns, now })]);
        }

        // [[place, text]] as lines, each text once: with its places' names unless it is true of them all.
        function lines(told) {
            const byText = new Map();
            told.forEach(([place, text]) => byText.set(text, [...byText.get(text) ?? [], place]));
            return [...byText].filter(([text]) => text)
                .map(([text, here]) => byText.size > 1 ? `${labels(here)}: ${text}` : text);
        }

        // The size an image is shown at in each place: the header's boxes have a fixed one, the other places the width the
        // site gives them on the widest device the group is put there for (known once a page with the place was shown).
        const widths = new Map();
        function tellSize(shown, device) {
            const { code } = chosen().dataset;
            const slots = slotsOf(chosen());
            for (const slot of new Set(shown.map(([name]) => name))) {
                const all = shown.filter(([name]) => name === slot).map(([, width]) => width);
                widths.set(`${slot} ${code} ${device}`, [...new Set([Math.max(...all), Math.min(...all)])]);
            }
            const sizes = slots.map(slot => {
                const width = widths.get(`${slot} ${code} ${devicesOf(chosen(), slot)[0]}`);
                return [map.place(slot).label, map.place(slot).size || (width ? `가로 ${width.join("px 또는 ")}px(선명하게는 ${2 * width[0]}px), 높이는 자유` : "그 화면을 누르면 나옵니다")];
            });
            const fixed = slots.some(slot => map.place(slot).size);
            document.querySelector("#image-size").textContent = !sizes.length ? "" : sizes.length === 1 ? `권장 크기: ${sizes[0][1]}`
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
            const same = new Set(shown.map(only)).size === 1;
            const where = same ? `${labels(shown)}에 나옵니다${only(shown[0]) && `(${only(shown[0])}에만)`}.`
                : `${shown.map(place => place.label + (only(place) && `(${only(place)})`)).join(", ")}에 나옵니다.`;
            window.adminPeriod.say(line, period, {
                where, never: never(),
                also: [...shortened() ? [shortened()] : [], ...lines(plans.map(([place, plan]) => [place, plan.line])),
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

        const placeOf = ({ slot, device }) => `${slot}:${device.toUpperCase()}`; // As the server reads it (BannerSpot).

        addPlace.addEventListener("click", () => fill(
            () => groupsApi(`${encodeURIComponent(list.value)}/slots/${placeOf(pressed)}`, { method: "PUT" }),
            group => `'${group.name}' 그룹에 ${SCREENS[pressed.device]}의 '${map.place(pressed.slot).label}' 자리를 더했습니다.`));
        addGroup.addEventListener("click", () => {
            const { slot, device, group } = pressed;
            if (group) {
                list.value = group.value;
                list.dispatchEvent(new Event("change", { bubbles: true }));
                return;
            }
            fill(() => groupsApi("", { method: "POST", json: { name: map.place(slot).label, slots: [placeOf(pressed)], active: true } }),
                made => `배너 그룹 '${made.name}'을(를) 만들었습니다. ${SCREENS[device]}에만 나옵니다.`);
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
                banners = [...page.querySelectorAll(".banner-values")].map(({ dataset }) => dataset);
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
