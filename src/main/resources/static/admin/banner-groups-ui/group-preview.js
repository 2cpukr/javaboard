"use strict";

// 미리보기 in the list of banner groups: the group's places on the site's own pages (banners-ui/place-map.js) with the banners
// that are running in them, one after the other by the arrows, also of a group that is switched off. It is only looked at.
(() => {
    const dialog = document.querySelector("#look-dialog");
    const request = window.adminApi.client("../api/admin/banner-groups");
    const { SCREENS } = window.placeMap;
    const ON = { pc: "onPc", phone: "onPhone", app: "inApp" };
    const turns = dialog.querySelector("#look-turns");
    let group = null; // The data-* of its row.
    let banners = [];
    let device = "pc";
    let at = 0;

    const slots = on => group.places.split(",").filter(Boolean).map(spot => spot.split(":"))
        .filter(([, screen]) => screen === on.toUpperCase()).map(([slot]) => slot);
    const running = () => banners.filter(banner => banner[ON[device]]);

    function draw({ imageUrl, paid }) {
        if (!imageUrl) {
            return map.words("구글 애드센스 광고가 나올 자리");
        }
        const box = document.createElement("div");
        box.className = "slot-item overflow-hidden rounded-2xl bg-white shadow-sm ring-1 ring-slate-200";
        box.append(Object.assign(document.createElement("img"), { className: "block h-auto", src: imageUrl, alt: "" }));
        if (paid) {
            box.append(Object.assign(document.createElement("span"), { className: "slot-mark", textContent: "광고" }));
        }
        return box;
    }

    function tellTurn() {
        const all = running();
        turns.hidden = !all.length;
        turns.querySelector("#look-name").textContent = all.length ? `${all[at].name} (${at + 1}/${all.length})` : "";
        turns.querySelectorAll("[data-turn]").forEach(button => { button.disabled = all.length < 2; });
    }

    function says(places) {
        const all = running().length;
        const here = places.map(({ dataset }) => map.place(dataset.slot));
        if (!here.length) {
            return slots(device).length ? "이 화면에는 이 그룹의 자리가 없습니다." : `${SCREENS[device]}에는 이 그룹의 자리가 없습니다.`;
        }
        if (!all) {
            return `${SCREENS[device]}에 지금 나올 배너가 없습니다.`;
        }
        const shows = all === 1 ? "배너 1개가 나옵니다."
            : here.some(place => place.turns === "true") ? `배너 ${all}개가 번갈아 나옵니다.` : `배너 ${all}개 중 맨 앞 하나만 나옵니다.`;
        return group.active !== "true" ? `꺼 둔 그룹이라 지금은 안 나옵니다. 켜면 ${shows}`
            : group.status === "ENDED" ? "기간이 끝난 그룹이라 안 나옵니다."
            : group.status === "SCHEDULED" ? `아직 시작하지 않은 그룹이라 지금은 안 나옵니다. 시작하면 ${shows}`
            : here.every(place => place.off === "true") ? "꺼 둔 위치라 지금은 안 나옵니다. 배너 위치 관리에서 켤 수 있습니다."
            : `게시 중인 ${shows}`;
    }

    const map = window.placeMap.start(dialog, {
        fields: [],
        looks: true,
        slots,
        code: () => group.code,
        shows(on) {
            device = on;
            at = 0;
            tellTurn();
        },
        draws: () => true,
        items: () => running().length ? [draw(running()[at])] : [],
        note: (on, page, places) => says(places)
    });

    turns.querySelectorAll("[data-turn]").forEach(button => button.addEventListener("click", () => {
        at = (at + Number(button.dataset.turn) + running().length) % running().length;
        tellTurn();
        map.paint();
    }));

    // Esc pressed on the page in the frame is handed on by the map, which the browser does not take for its own.
    dialog.addEventListener("keydown", event => event.key === "Escape" && dialog.close());

    for (const button of document.querySelectorAll(".look-group")) {
        button.addEventListener("click", async () => {
            const { dataset } = button.closest("tr").querySelector(".edit-group");
            try {
                const read = await window.adminDialogs.readFor(button, () => request(`${encodeURIComponent(dataset.id)}/banners`));
                if (!read) {
                    return;
                }
                group = { places: "", ...dataset, active: String(button.closest("tr").querySelector(".row-on").checked) };
                banners = read;
                dialog.querySelector("#look-preview-title").textContent = `'${group.name}' 미리보기`;
                map.open();
                dialog.showModal();
            } catch (error) {
                window.adminNotice.failed(error);
            }
        });
    }
})();
