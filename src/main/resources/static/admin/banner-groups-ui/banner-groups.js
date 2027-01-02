"use strict";

const request = window.adminApi.client("../api/admin/banner-groups");
const dialog = document.querySelector("#group-dialog");
const form = document.querySelector("#group-form");

const COLUMN = "HOME_COLUMN";
const layoutOf = page => page?.querySelector("#group-dialog")?.dataset.homeLayout;
let layout = layoutOf(document) ?? "";
let home = places();

function places() {
    return window.homePlaces.start(layout, () => form.elements.code.value.trim());
}

// A box for each place on each device that has it (value "HOME_TOP:PC"): one ticked or not leaves the other devices alone.
const boxes = [...form.elements.slots];
const spot = (slot, device) => `${slot}:${device.toUpperCase()}`;
const box = (slot, device) => boxes.find(one => one.value === spot(slot, device));
const partsOf = ({ value }) => ({ slot: value.split(":")[0], device: value.split(":")[1].toLowerCase() });
const ticked = () => boxes.filter(one => one.checked);
const slots = device => ticked().map(partsOf).filter(one => one.device === device).map(one => one.slot);
const { SCREENS } = window.placeMap;

// A place on a device is one group's alone at a time, so one that another group shows in meanwhile is not for choosing here
// until that one is switched off, or off the place; one chosen before this group was switched on or given those days, or put in it
// together before that was so, is told of. Between the home page's boxes each group has places of its own.
let others = []; // The other groups: their rows' edit buttons, as the server has them.
const spotsOf = ({ places }) => places ? places.split(",") : []; // None once a group was taken off its last place.
const OPEN = "9999-12-31T23:59";
const rowOf = (id, page = list) => page.querySelector(`.banner-group-row[data-id="${CSS.escape(id)}"]`);
/** Whether the group and this one, as the form has it, show at some time from now on. */
function meets({ active, startsAt, endsAt }) {
    const now = period.now();
    const later = (one, other) => one > other ? one : other;
    return form.elements.active.checked && active === "true"
        && later(later(startsAt || "", period.startsAt() ?? ""), now) < [endsAt || OPEN, period.endsAt() ?? OPEN].sort()[0];
}
const sharing = (slot, device) => slot === COLUMN ? []
    : others.filter(({ dataset }) => spotsOf(dataset).includes(spot(slot, device)) && meets(dataset));
const owners = (slot, device) => box(slot, device)?.checked || saved?.includes(spot(slot, device)) ? [] : sharing(slot, device);
const quoted = groups => groups.map(({ dataset }) => `'${dataset.name}'`).join(", ");
const TAKE_OFF_FIRST = "그 그룹을 끄거나 거기서 이 자리를 빼야 고를 수 있습니다.";
const ownerButton = one => one.closest("td").querySelector(".slot-owner");

// Where the group's banners will show: the site's pages with every place named (banners-ui/place-map.js), its own marked,
// and on the home page also the gaps between its boxes (banners-ui/home-places.js). Pressing a place is ticking it for the
// device shown in the form's list, which holds the choice for every page and device.
const namesOn = page => new Map([...page.querySelectorAll(".edit-group")].map(({ dataset }) => [dataset.code, dataset.name]));
let names = namesOn(document);
let saved = null; // The places of the group being changed as the server has them.
let revision = null; // What the group was then (BannerGroupAdminView), sent back so that saving puts nothing older over it.
let sold = null; // What to say of the banners paid for in it (BannerSalesDesk) before they come off the site with it, and whether it was on.
let wasOn = false;
let wasShown = []; // When it was to show then.
let replaces = null; // The id of the group it was copied from and is yet to show in the stead of.
let list = document; // The page with the groups' rows, as the server had them when this one was opened or saved.
let copying = null; // The data-* of the group this new one is a copy of.
let looked = null; // The slot ticked last, and the device of the box ticked or not last.
let turned = null;
let leaving = null; // The box of the place this group was opened for to be taken off it.
const map = window.placeMap.start(dialog, {
    fields: [document.querySelector("#group-slots")],
    slots,
    code: () => form.elements.code.value.trim(),
    look: () => looked,
    turn() {
        const device = turned;
        turned = null; // Once: another device may be turned to by its button.
        return device;
    },
    shows(device) {
        shown = device;
        document.querySelectorAll("#group-slots [data-screen]").forEach(cell => cell.classList.toggle("bg-indigo-50", cell.dataset.screen === device));
    },
    has: place => place.dataset.slot === COLUMN ? own(place) && home.has(place) : Boolean(box(place.dataset.slot, shown)?.checked),
    taken: (place, device) => owners(place.dataset.slot, device).length > 0,
    count: (slot, device) => slot === COLUMN ? home.count(device) : 1,
    nameOf: code => names.get(code),
    pick(place, device) {
        // Another group's place between the boxes is not this group's: only the gaps are.
        if (place.dataset.slot === COLUMN) {
            return false;
        }
        const one = box(place.dataset.slot, device);
        if (owners(place.dataset.slot, device).length) {
            tellOwner(one, map.anchor(place));
            return false;
        }
        one.checked = !one.checked;
        looked = one.checked ? place.dataset.slot : null;
        return true;
    },
    refuses: place => place.dataset.slot === COLUMN
        ? `'${names.get(place.dataset.group) ?? place.dataset.group}' 그룹의 자리입니다. 이 그룹은 상자 사이의 점선 자리를 누르세요.`
        : `${quoted(owners(place.dataset.slot, shown))} 그룹이 쓰는 자리입니다. ${TAKE_OFF_FIRST}`,
    arrange: (page, device) => home.arrange(page, device),
    press(target) {
        if (target.closest(`.site-slot[data-slot="${COLUMN}"]`) && !own(target.closest(".site-slot")) || !home.press(target)) {
            return false;
        }
        box(COLUMN, shown).checked = home.count(shown) > 0;
        looked = null;
        return true;
    },
    items(held, here, place, device) {
        const { slot } = place.dataset;
        const theirs = owners(slot, device);
        if (theirs.length) {
            return [map.words(`${quoted(theirs)} 그룹의 자리`)];
        }
        const was = Boolean(saved) && (slot === COLUMN ? own(place) && !home.added(place) : saved.includes(spot(slot, device)));
        if (!here && !was) {
            return [];
        }
        const also = quoted(sharing(slot, device));
        const words = map.words(!here ? "뺀 자리 (저장 전)" : !was && saved ? "✓ 더한 자리 (저장 전)"
            : `✓ 이 그룹의 자리${also && ` (${also} 그룹과 겹침)`}`);
        words.classList.add(here ? "place-mine" : "place-left");
        return [words];
    },
    draws: () => true,
    note: (device, page) => !form.elements.active.checked ? "꺼 둔 그룹이라 저장해도 배너가 나오지 않습니다."
        : page === "HOME" && home.value()?.added.length ? "저장하면 첫 화면 배치(home.rows)에 이 자리가 적힙니다. 그 뒤로는 배치에 적힌 상자만 나오니, 새 게시판은 사이트 설정에 더해 주세요."
        : `${SCREENS[device]}에 나올 자리를 고르는 중입니다. 누르면 더해지고 다시 누르면 빠집니다. ${Object.keys(SCREENS).filter(one => one !== device).map(one => SCREENS[one]).join("과 ")}의 자리는 그대로입니다.`
});
let shown = "pc"; // The device on the map.
const says = form.querySelector("[data-says]");
const period = window.adminPeriod.start(form, () => {
    tellChoice();
    map.paint();
});
const checked = window.adminFormCheck.start(form, period.problems);
const own = place => place.dataset.group === form.elements.code.value.trim();

/** Boxes in words, each place once with its devices: "첫 화면 맨 위(PC 웹·모바일웹)". */
function inWords(some) {
    const devices = new Map();
    some.map(partsOf).forEach(({ slot, device }) => devices.set(slot, [...devices.get(slot) ?? [], SCREENS[device]]));
    return [...devices].map(([slot, all]) => `${map.place(slot).label}(${all.join("·")})`).join(", ");
}

/** Whose the pressed place is, beside it, and the way to that group: nothing is taken off a group from another's form. */
async function tellOwner(one, beside) {
    const { slot, device } = partsOf(one);
    const theirs = owners(slot, device);
    const [first] = theirs;
    const going = await window.askBox(beside, `${quoted(theirs)} 그룹이 쓰는 자리입니다.`, {
        note: TAKE_OFF_FIRST,
        answers: [{ label: "닫기", answer: false },
            { label: window.adminDialogs.unsaved(dialog) ? "저장 안 하고 그 그룹 열기" : "그 그룹 열기", answer: true }]
    });
    if (going) {
        const row = document.querySelector(`.edit-group[data-id="${CSS.escape(first.dataset.id)}"]`);
        await openForm(row ?? first, data => ({ ...data, leaves: one.value }), ownerButton(one));
        one.focus();
    }
}

/** The name of the group that has a place in its box's stead, and which of this group's places another one has too. */
function tellOwners() {
    const shared = new Map();
    for (const one of boxes) {
        const { slot, device } = partsOf(one);
        const [theirs] = owners(slot, device);
        const button = ownerButton(one);
        one.closest(".slot-box").hidden = Boolean(theirs);
        button.hidden = !theirs;
        if (theirs) {
            const { name } = theirs.dataset;
            button.firstElementChild.textContent = button.title = name;
            button.setAttribute("aria-label", `${one.getAttribute("aria-label")}: '${name}' 그룹이 쓰는 자리`);
        }
        const also = one.checked ? quoted(sharing(slot, device)) : "";
        ["ring-2", "ring-amber-500", "ring-offset-2"].forEach(style => one.classList.toggle(style, Boolean(also)));
        one.removeAttribute("aria-describedby");
        if (also) {
            one.setAttribute("aria-describedby", "slots-shared");
            shared.set(also, [...shared.get(also) ?? [], one]);
        }
    }
    document.querySelector("#slots-taken").hidden = !dialog.querySelector(".slot-owner:not([hidden])");
    document.querySelector("#slots-shared").textContent = shared.size
        ? `${[...shared].map(([also, some]) => `${inWords(some)} 자리는 ${also} 그룹도`).join(", ")} 쓰고 있어 겹칩니다. 그 그룹을 끄거나, 기간이 겹치지 않게 하거나, 둘 가운데 하나에서 빼 주세요.` : "";
}

document.querySelectorAll(".slot-owner").forEach(button =>
    button.addEventListener("click", () => tellOwner(button.closest("td").querySelector("input"), button)));

// What the choice means, whichever page is beside the form: devices that show none of it, and rooms of different sizes.
function tellChoice() {
    const chosen = ticked().map(one => map.place(partsOf(one).slot));
    form.elements.homePlaces.value = JSON.stringify(home.value());
    for (const { slot, device } of boxes.map(partsOf).filter(one => one.slot === COLUMN)) {
        box(slot, device).closest("label").querySelector(".slot-places").textContent = home.count(device) > 1 ? `${home.count(device)}곳` : "";
    }
    tellOwners();
    const none = Object.keys(SCREENS).filter(device => !slots(device).length).map(device => SCREENS[device]);
    const rooms = new Set(ticked().map(one => one.dataset.room));
    const sizes = rooms.size > 1 ? `고른 위치의 칸 크기가 서로 다릅니다(${[...rooms].join(", ")}). 같은 그림이 칸마다 다른 크기로 나오고${chosen.some(place => place.size) ? ", 머리글 칸은 비율이 안 맞으면 옆이 빕니다" : " 좁은 칸에서는 작아집니다"}. 그림을 따로 쓰려면 그룹을 나누세요.` : "";
    const leaves = leaving?.checked ? `'${form.elements.name.value}' 그룹입니다. ${inWords([leaving])} 자리를 비우려면 체크를 풀고 저장하세요.` : "";
    document.querySelector("#slots-note").textContent = chosen.length
        ? [leaves, none.length ? `${none.join("·")}에는 고른 위치가 없어 나오지 않습니다.` : "", sizes].filter(Boolean).join("\n")
        : saved ? "고른 위치가 없어 이 그룹의 배너는 나오지 않습니다." : "";
    window.adminPeriod.say(says, period, {
        where: "이 그룹의 배너가 나옵니다.", never: saved && !chosen.length ? "고른 위치가 없어 저장해도 보이지 않습니다." : null,
        saved: window.adminDialogs.saved(dialog)
    });
}

// Before the map's own listener paints the choice.
document.querySelector("#group-slots").addEventListener("change", event => {
    if (event.target.name === "slots") {
        const { slot, device } = partsOf(event.target);
        looked = event.target.checked ? slot : null;
        turned = device;
        if (slot === COLUMN) {
            home.all(event.target.checked, device);
        }
    }
    tellChoice();
}, true);
form.elements.active.addEventListener("change", () => {
    tellChoice();
    map.paint();
});

/** The group the sold banners of the one with this id show on in once it shows instead (data-replaces), in words. */
function heir(id) {
    const row = id && document.querySelector(`.edit-group[data-replaces="${CSS.escape(id)}"]`);
    return row ? ` 복사한 '${row.dataset.name}' 그룹이 이어서 켜지면 거기서 이어서 나옵니다.` : "";
}

/**
 * Of the group a copy is to show in the stead of, where the banners paid for will not show any more once the copy is on in
 * these places, in words; "" when that is nowhere. A place another group keeps them in until they end is not one.
 */
function comesOff(before, places, page) {
    const row = before && rowOf(before, page);
    if (!row?.dataset.paid) {
        return "";
    }
    const ids = row.dataset.paid.split(" ");
    const until = row.dataset.paidUntil || OPEN;
    const dataOf = one => one.querySelector(".edit-group").dataset;
    const keeps = one => dataOf(one).status === "LIVE" && (dataOf(one).endsAt || OPEN) >= until
        && ids.every(id => one.dataset.paid?.split(" ").includes(id));
    const stay = [...places, ...[...page.querySelectorAll(".banner-group-row")].filter(keeps).flatMap(one => spotsOf(dataOf(one)))];
    const left = stay.map(value => ({ value }));
    const lost = spotsOf(dataOf(row)).filter(one => !stay.includes(one) && map.place(partsOf({ value: one }).slot).off !== "true")
        .map(value => ({ value }));
    // A device with no place left is told by its name alone.
    const has = (some, device) => some.some(one => partsOf(one).device === device);
    const bare = Object.keys(SCREENS).filter(device => has(lost, device) && !has(left, device));
    const where = [bare.map(device => SCREENS[device]).join("·"), inWords(lost.filter(one => !bare.includes(partsOf(one).device)))];
    return lost.length ? `돈 받은 광고 ${ids.length}개가 ${where.filter(Boolean).join(", ")}에는 안 나오게 됩니다.` : "";
}

/** Asks before banners somebody paid for come off the site with the group or its places; throws when it is not to be saved. */
async function askAboutSold(id, { active }) {
    const left = ticked().map(one => one.value);
    const loses = !sold || !wasOn ? null
        : !active.checked ? "그룹을 끄면 그 광고도 안 나옵니다."
        : !left.length ? "자리를 모두 빼면 그 광고도 안 나옵니다."
        : String(wasShown) !== String([period.startsAt(), period.endsAt()]) && (!period.begun() || period.endsAt())
            ? "이 기간 밖에는 그 광고도 안 나옵니다."
        : saved.some(one => !left.includes(one)) || home.value()?.removed.length ? "뺀 자리에는 그 광고도 안 나옵니다." : null;
    const told = loses ? `${sold} ${loses}${heir(id)}` : active.checked && !wasOn ? comesOff(replaces, left, list) : "";
    if (told && !await window.askBox(document.querySelector("#group-submit"), `${told} 저장할까요?`)) {
        throw Object.assign(new Error("저장하지 않았습니다."), { status: 409 });
    }
}

const openForm = window.adminDialogs.editor({
    dialog,
    title: document.querySelector("#group-title"),
    titles: { create: "그룹 등록", edit: "배너 그룹 수정" },
    createButton: "#open-create",
    editButtons: ".edit-group",
    errors: document.querySelector("#group-errors"),
    submit: document.querySelector("#group-submit"),
    labels: { ...window.adminPeriod.labels, startsAt: "시작하는 날", endsAt: "끝나는 날", name: "이름", description: "설명", slots: "표시 위치", active: "사용", homePlaces: "첫 화면 자리" },
    fresh: true,
    fill(fields, data, page) {
        copying = data && !data.id ? data : null;
        replaces = copying?.copied.id ?? data?.replaces;
        list = page;
        saved = data?.id ? spotsOf(data) : null;
        revision = data?.revision ?? null;
        sold = data?.sold ?? null;
        wasOn = data?.active === "true";
        period.fill(data?.startsAt, data?.endsAt);
        wasShown = [period.startsAt(), period.endsAt()];
        leaving = boxes.find(one => one.value === data?.leaves) ?? null;
        const place = leaving && partsOf(leaving);
        looked = place?.slot ?? null;
        turned = null;
        names = namesOn(page);
        others = [...page.querySelectorAll(".edit-group")].filter(({ dataset }) => dataset.id !== data?.id);
        layout = layoutOf(page);
        home = places();
        fields.code.value = data?.code ?? ""; // Hidden, so the form's reset leaves it.
        if (data) {
            boxes.forEach(one => { one.checked = spotsOf(data).includes(one.value); });
            fields.name.value = data.name;
            fields.description.value = data.description ?? "";
            fields.active.checked = data.active === "true";
        }
        if (copying) {
            home.beside(copying.copied.code);
        }
        tellCopy();
        tellChoice();
        map.open(place?.slot, place?.device);
    },
    async save(id, fields) {
        return checked(async () => {
            await askAboutSold(id, fields);
            return request(id ? encodeURIComponent(id) : "", {
                method: id ? "PUT" : "POST",
                json: {
                    slots: ticked().map(one => one.value), code: fields.code.value, name: fields.name.value,
                    description: fields.description.value, active: fields.active.checked,
                    startsAt: period.startsAt(), endsAt: period.endsAt(),
                    homePlaces: home.value(), revision, copyOf: copying?.copied.id
                }
            });
        });
    },
    doneMessage: (fields, adding) => `배너 그룹 '${fields.name.value.trim()}'을(를) ${!adding ? "수정" : copying ? "복사해 등록" : "등록"}했습니다.`,
    // Saving may have changed the home page's layout: the next places are chosen in the one the site has now.
    stays(group, page) {
        const before = saved ?? [];
        saved = spotsOf(group);
        const between = [...before, ...saved].some(one => one.startsWith(COLUMN));
        revision = group.revision;
        list = page ?? list;
        const now = rowOf(group.id)?.querySelector(".edit-group").dataset;
        sold = now?.sold ?? null;
        replaces = now?.replaces;
        wasOn = group.active;
        wasShown = [period.startsAt(), period.endsAt()];
        copying = null;
        tellCopy();
        looked = leaving = null;
        form.elements.code.value = group.code; // Chosen by the server when it was left empty.
        names.set(group.code, group.name);
        const arranged = between && layoutOf(page) || layout;
        if (arranged === layout) {
            home.clear();
        } else {
            layout = arranged;
            home = places();
            map.reload();
        }
        tellChoice();
        map.paint();
    }
});

/** What is copied and what comes later, above a copy's form. */
function tellCopy() {
    const note = document.querySelector("#group-copy-note");
    note.hidden = !copying;
    note.textContent = copying ? `'${copying.copied.name}' 그룹의 자리를 복사하고, ${Number(copying.copied.banners)
        ? `배너 ${copying.copied.banners}개는 새로 만들지 않고 함께 씁니다. 배너를 고치면 두 그룹에서 같이 바뀝니다.` : "배너는 아직 없습니다."} 고쳐 둔 뒤 원래 그룹을 끄고 이 그룹을 켜면 바뀝니다.` : "";
}

// 복사: a new group in the same places with the same banners, switched off, so that it can be made ready and then put in
// the other's place. Its days are its own.
for (const button of document.querySelectorAll(".copy-group")) {
    button.addEventListener("click", async () => {
        const COPY = " (복사)";
        await openForm(button.closest("tr").querySelector(".edit-group"), ({ id, code, name, description, places, banners }) => ({
            copied: { id, code, name, banners }, name: name.slice(0, 100 - COPY.length) + COPY, description, places, active: "false"
        }), button);
        if (copying && dialog.open) {
            form.elements.name.select();
        }
    });
}

// Switching a group off takes all of its banners off the site, so it is asked first; paid ones are told of (data-sold).
// Switching one on is asked about only when paid ones come off a place with it: a copy left without some of its group's places.
window.adminApi.switches(".row-on", {
    asks(box) {
        const { id, sold: paid, replaces: before, ...data } = box.closest("tr").querySelector(".edit-group").dataset;
        if (box.checked) {
            const told = comesOff(before, spotsOf(data), document);
            return !told || window.askBox(box, `${told} 켤까요?`);
        }
        return window.askBox(box, paid ? `${paid} 끄면 그 광고도 안 나옵니다.${heir(id)} 끌까요?`
            : "끄면 이 그룹의 배너가 모두 안 나옵니다. 끌까요?");
    },
    save: box => request(`${box.closest("tr").dataset.id}/on`, { method: "PUT", json: { on: box.checked } }),
    what: box => `배너 그룹 '${box.dataset.name}'을(를)`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-group",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `배너 그룹 '${name}'을(를) 삭제했습니다.`
});

// From the banner slots screen (자리 고르기).
window.adminDialogs.fromAddress("group-", id =>
    document.querySelector(`.edit-group[data-id="${CSS.escape(id)}"]`)?.click());
