"use strict";

// The banner form's groups and places (admin/banners.html): a banner is in every group that is ticked. While none is, a place
// pressed on the map (place-map.js) ticks the group that shows there on that device; after that it is offered to put the banner in
// that group too, as a place is one group's alone, and a place no group shows in can be given to a ticked group, or a new one,
// at once. A banner shows where its groups that are on are put on a device, if it is for that device itself (보일 기기). The
// banner being made is drawn in every such place (while none of its groups is on, in those of all), and what saving does is told above the button: when and where it will show, what keeps it from being seen, and
// what else is booked there meanwhile (banner-booking.js). The banner is not saved here.
// bannerPlaces.start(dialog, form) returns { period, take(page), tick(ids), groups(), open(id), saved(id) }: take(page) puts
// the groups and banners of the page as the server has it now in the form, before it is filled; tick(ids) ticks those groups
// and no others, groups() are the ids of the ticked ones; period is the form's days
// (common-ui/period.js), filled before open(id) is called (id: the banner, null for a new one); saved(id) once it was saved
// and the form stays open.
(() => {
    const COLUMN = "HOME_COLUMN";

    function start(dialog, form) {
        const image = document.querySelector("#image-preview");
        const list = form.querySelector("#banner-groups");
        const line = form.querySelector("[data-says]");
        const shareNote = document.querySelector("#share-note");
        const shareHint = shareNote.textContent;
        const groups = () => [...list.querySelectorAll("input")];
        const ticked = () => groups().filter(group => group.checked);
        const tick = ids => groups().forEach(group => { group.checked = ids.includes(group.value); });
        let banners = []; // Once for each group they are in (groupId).
        let editing = null;
        let pressed = null; // { slot, device, group }: the pressed place none of the ticked groups shows in, and a group that does, if any.
        const addPlace = dialog.querySelector("#place-add");
        const addGroup = dialog.querySelector("#place-group");
        const groupsApi = window.adminApi.client("../api/admin/banner-groups");

        // By how near they are to showing.
        const STANDS = ["LIVE", "SCHEDULED", "OFF", "ENDED"];
        const nearest = some => some.sort((one, other) => STANDS.indexOf(one.dataset.status) - STANDS.indexOf(other.dataset.status));
        const isOn = ({ dataset }) => ["LIVE", "SCHEDULED"].includes(dataset.status);
        /** The groups the banner shows with: the ticked ones that are on, or all of them while none is. */
        function chosen() {
            const all = nearest(ticked());
            const on = all.filter(isOn);
            return on.length ? on : all;
        }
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

        // Where the chosen groups' banners show, each as the server describes it (place-map.js), with the group and the devices
        // that show this one.
        const places = () => chosen().flatMap(group => slotsOf(group).map(slot => ({ ...map.place(slot), slot, group,
            turns: map.place(slot).turns === "true", devices: showing(group, slot, kind()) })));
        const labels = some => [...new Set(some.map(place => place.label))].join(", ");
        // Each place once, whichever of the groups show there.
        const once = some => [...new Set(some.map(place => place.slot))].map(slot => some.filter(place => place.slot === slot)).map(same =>
            ({ ...same[0], devices: devices.filter(device => same.some(place => place.devices.includes(device))) }));
        const slotsOn = device => [...new Set(chosen().flatMap(group => slotsOf(group, device)))];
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
        const isIn = (group, place, device) => slotsOf(group, device).some(slot => map.holds(place, slot, group.dataset.code));
        const groupsIn = (place, device) => nearest(groups().filter(group => isIn(group, place, device)));
        // The days of something shown, or what is left of them from "from" until "to".
        const within = ({ startsAt, endsAt }, from = "", to = window.bannerBooking.FOREVER) => ({
            from: [startsAt || "", from].sort()[1], to: [endsAt || window.bannerBooking.FOREVER, to].sort()[0] });

        let shown = "pc"; // The device on the map.
        const map = window.placeMap.start(dialog, {
            fields: [list],
            slots: slotsOn,
            shows: device => { shown = device; },
            has: place => chosen().some(group => isIn(group, place, shown)),
            nameOf: code => groups().find(group => group.dataset.code === code)?.dataset.name,
            pick(place, device) {
                const here = groupsIn(place, device);
                const held = () => here.some(group => chosen().includes(group));
                if (here.length && !ticked().length) {
                    tick([here[0].value]);
                }
                return held();
            },
            // None of the groups is there: the banner goes in the one that is too, or that place to one of them or a new one.
            offer(place, device) {
                const { slot } = place.dataset;
                const group = groupsIn(place, device).find(one => slot === COLUMN || isOn(one));
                pressed = { slot, device, group };
                const { label } = map.place(slot);
                const [main] = chosen();
                const mine = main?.dataset.name;
                // A place between the home page's boxes is made in the group's own form.
                addPlace.hidden = Boolean(group) || slot === COLUMN || !main;
                addPlace.textContent = `'${mine}' 그룹에 이 자리 더하기`;
                addGroup.textContent = group ? `'${group.dataset.name}' 그룹에도 넣기` : "새 그룹 만들기";
                if (slot === COLUMN) {
                    return group ? `이 자리는 '${group.dataset.name}' 그룹만 씁니다.`
                        : "이 자리를 쓰는 배너 그룹이 없습니다.";
                }
                if (group) {
                    return `${SCREENS[device]}의 '${label}' 자리는 '${group.dataset.name}' 그룹이 씁니다. 이 배너를 여기에도 내려면 그 그룹에도 넣으세요.`;
                }
                const also = main ? banners.filter(banner => banner.groupId === main.value && banner.id !== editing).length : 0;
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
            elsewhere: () => `보일 기기를 ${kind().device === "PC" ? "PC" : "모바일"}로 골랐는데 이 그룹의 자리는 ${named(devices.filter(device => slotsOn(device).length))}에만 있어 저장해도 보이지 않습니다.`,
            noAds: () => "이 그룹의 자리는 앱에만 있는데 앱에는 애드센스 배너가 나오지 않습니다."
        };
        const hidden = ({ off, slot, group, devices }) => off === "true" ? "off" : devices.length ? null
            : !devicesOf(group, slot).some(device => isFor(kind(), device)) ? "elsewhere"
            : slot === COLUMN ? "unplaced" : "noAds";

        // Why none of the places shows it, or null.
        function never() {
            const here = places();
            if (!chosen().length) {
                return "배너 그룹을 하나 이상 고르세요.";
            }
            if (!chosen().some(isOn)) {
                return chosen().some(({ dataset }) => dataset.active !== "true") ? "꺼 둔 배너 그룹이라 저장해도 보이지 않습니다."
                    : "기간이 끝난 배너 그룹이라 저장해도 보이지 않습니다.";
            }
            if (!runs().length) {
                return "이 배너 그룹의 기간과 겹치지 않아 저장해도 보이지 않습니다.";
            }
            if (!here.length) {
                return "자리가 없는 배너 그룹이라 저장해도 보이지 않습니다. 배너 그룹 수정 창에서 자리를 고르세요.";
            }
            const why = new Set(here.map(hidden));
            return why.has(null) ? null : why.size === 1 ? NEVER[[...why][0]](labels(here))
                : "고른 위치가 꺼져 있거나 이 기기에 없어 저장해도 보이지 않습니다. 배너 위치 관리에서 위치를 켜세요.";
        }

        // The banner's days from now on that the group shows too.
        function daysWith(group) {
            const { from, to } = within(group.dataset, period.now());
            return within({ startsAt: period.startsAt(), endsAt: period.endsAt() }, from, to);
        }

        // Those days with any of its groups, one after the other: [{ from, to }]. A group that goes on where another ends makes one of both.
        function runs() {
            const all = chosen().map(daysWith).filter(({ from, to }) => from < to).sort((one, other) => one.from < other.from ? -1 : 1);
            return all.reduce((joined, { from, to }) => {
                const last = joined.at(-1);
                return !last || last.to < from ? [...joined, { from, to }] : [...joined.slice(0, -1), { from: last.from, to: [last.to, to].sort()[1] }];
            }, []);
        }

        // What its groups leave of its days, when that is less; null when not.
        function shortened() {
            const { day, last } = window.adminPeriod.words;
            const now = period.now();
            const all = runs();
            const cut = all.map(({ from, to }) => [from > now && (from !== period.startsAt() || all.length > 1) ? `${day(from, now)}부터` : "",
                to !== (period.endsAt() ?? window.bannerBooking.FOREVER) ? `${last(to, now)}까지` : ""].filter(Boolean).join(" ")).filter(Boolean);
            return cut.length ? `배너 그룹의 기간 때문에 ${cut.join(", ")}만 나옵니다.` : null;
        }

        // For each place that shows the banner, the others that show or are to show there on its devices, in its order, and what they mean
        // for this one's days: [[place, bannerBooking.of(...)]].
        function booked() {
            const { of } = window.bannerBooking;
            const { elements: { type, share, sortOrder } } = form;
            const now = period.now();
            const like = { type: type.value, share: Math.max(0, Number(share.value) || 0) };
            // One between the home page's boxes is its group's alone.
            const others = ({ slot, group: here }, mineStands) => banners.filter(({ id, status, groupId }) => {
                const group = groupOf(groupId);
                return id !== editing && ["LIVE", "SCHEDULED"].includes(status) && group && (slot !== COLUMN || group === here);
            }).sort((one, other) => before(standing(one), standing(other)) ? -1 : 1).map(banner => ({ banner, days: within(banner, ...Object.values(within(groupOf(banner.groupId).dataset))) }))
                .filter(({ days }) => days.from < days.to).map(({ banner, days }) => ({
                name: banner.name, ...days,
                devices: showing(groupOf(banner.groupId), slot, banner), type: banner.type, share: Number(banner.share),
                scheduled: banner.status === "SCHEDULED", first: before(standing(banner), mineStands)
            }));
            return places().filter(place => !hidden(place)).map(place => [place, { ...like, ...daysWith(place.group), devices: place.devices }])
                .filter(([, mine]) => mine.from < mine.to).map(([place, mine]) => [place, of(mine,
                    others(place, standing({ groupId: place.group.value, sortOrder: sortOrder.value, id: editing ?? Infinity })), { turns: place.turns, now })]);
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
            const code = chosen().map(({ dataset }) => dataset.code).join(" ");
            const slots = [...new Set(places().map(place => place.slot))];
            for (const slot of new Set(shown.map(([name]) => name))) {
                const all = shown.filter(([name]) => name === slot).map(([, width]) => width);
                widths.set(`${slot} ${code} ${device}`, [...new Set([Math.max(...all), Math.min(...all)])]);
            }
            const sizes = slots.map(slot => {
                const width = widths.get(`${slot} ${code} ${devices.find(one => slotsOn(one).includes(slot))}`);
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
            document.querySelector("#order-field").hidden = here.every(place => place.turns) && here.length > 0;
            document.querySelector("#share-field").hidden = !here.some(place => place.turns);
            const known = !Object.keys(period.problems()).length && !period.never();
            const plans = known ? booked() : [];
            shareNote.textContent = lines(plans.filter(([place]) => place.turns).map(([place, { shares }]) => [place, shares])).join("\n") || shareHint;
            const shown = once(here.filter(place => !hidden(place)));
            const left = once(here.filter(place => ["off", "unplaced"].includes(hidden(place)) && !shown.some(({ slot }) => slot === place.slot)));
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
                await readGroups(group.id);
                window.adminNotice.show(done(group));
            } catch (error) {
                dialog.querySelector("#banner-preview-status").textContent = `바꾸지 못했습니다. ${error.message}`;
            } finally {
                addPlace.disabled = addGroup.disabled = false;
            }
        }

        const placeOf = ({ slot, device }) => `${slot}:${device.toUpperCase()}`; // As the server reads it (BannerSpot).

        addPlace.addEventListener("click", () => fill(
            () => groupsApi(`${encodeURIComponent(chosen()[0].value)}/slots/${placeOf(pressed)}`, { method: "PUT" }),
            group => `'${group.name}' 그룹에 ${SCREENS[pressed.device]}의 '${map.place(pressed.slot).label}' 자리를 더했습니다.`));
        addGroup.addEventListener("click", () => {
            const { slot, device, group } = pressed;
            if (group) {
                group.checked = true;
                list.dispatchEvent(new Event("change", { bubbles: true }));
                return;
            }
            fill(() => groupsApi("", { method: "POST", json: { name: map.place(slot).label, slots: [placeOf(pressed)], active: true } }),
                made => `배너 그룹 '${made.name}'을(를) 만들었습니다. ${SCREENS[device]}에만 나옵니다.`);
        });

        const groupsOn = page => page?.querySelector("#banner-groups");

        // Groups made or changed here or in another tab are in the list once the administrator is back, one made here ticked; what
        // was filled in stays.
        async function readGroups(made = null) {
            const fresh = groupsOn(await window.adminApi.pageNow());
            if (!fresh?.children.length || !dialog.open || fresh.innerHTML === list.innerHTML) {
                return;
            }
            const before = ticked().map(group => group.value);
            list.replaceChildren(...fresh.children);
            tick([...before, String(made)]);
            window.adminDialogs.tell(dialog); // One that was ticked may be gone.
            tell();
            map.reload();
        }

        document.addEventListener("visibilitychange", () => document.visibilityState === "visible" && dialog.open && readGroups());

        return {
            period,
            take(page) {
                list.replaceChildren(...groupsOn(page).cloneNode(true).children);
                tick(groups().length === 1 ? [groups()[0].value] : []); // A new banner's are for choosing when there are several.
                banners = [...page.querySelectorAll(".banner-values")].flatMap(({ dataset }) =>
                    dataset.groupIds.split(",").map(groupId => ({ ...dataset, groupId })));
            },
            tick,
            groups: () => ticked().map(group => group.value),
            open(id) {
                editing = id;
                tell();
                map.open();
                queueMicrotask(() => { // Once the dialog is open.
                    list.scrollTop = ticked()[0] ? ticked()[0].parentElement.offsetTop - list.firstElementChild.offsetTop : 0;
                });
            },
            saved(id) {
                editing = String(id);
                tell();
            }
        };
    }

    window.bannerPlaces = { start };
})();
