"use strict";

// The banner slots page: a slot's switch, how its banners share it and its mouse effect are saved as soon as they are
// chosen (PUT ../api/admin/banner-slots/{slot}/on, .../turns, .../hover); on failure the choice goes back.
const request = window.adminApi.client("../api/admin/banner-slots");

// One at a time: every slot's choice is in one setting on the server.
let saving = Promise.resolve();

function save(field, what, json) {
    field.disabled = true;
    const done = saving.then(() => request(`${encodeURIComponent(field.dataset.slot)}/${what}`, { method: "PUT", json }));
    saving = done.catch(() => {});
    return done.finally(() => {
        field.disabled = false;
        field.focus();
    });
}

for (const select of document.querySelectorAll(".slot-hover")) {
    let saved = select.value;
    select.addEventListener("change", async () => {
        try {
            await save(select, "hover", { hover: select.value });
            saved = select.value;
            window.adminNotice.show(`${select.dataset.name}의 마우스 효과를 '${select.selectedOptions[0].text}'(으)로 바꿨습니다.`);
        } catch (error) {
            select.value = saved;
            window.adminNotice.show("마우스 효과를 바꾸지 못했습니다. 다시 골라 보세요.");
        }
    });
}

for (const select of document.querySelectorAll(".slot-turns")) {
    const saved = select.value;
    select.addEventListener("change", async () => {
        try {
            await save(select, "turns", { turns: select.value === "true" });
            window.adminNotice.reloadWith(`${select.dataset.name}에 배너가 여러 개면 '${select.selectedOptions[0].text}' 나옵니다.`);
        } catch (error) {
            select.value = saved;
            window.adminNotice.show("보이는 방법을 바꾸지 못했습니다. 다시 골라 보세요.");
        }
    });
}

for (const box of document.querySelectorAll(".slot-on")) {
    box.addEventListener("change", async () => {
        try {
            await save(box, "on", { on: box.checked });
            // The numbers of banners showing now change with it.
            window.adminNotice.reloadWith(`${box.dataset.name} 위치를 ${box.checked ? "켰습니다" : "껐습니다"}.`);
        } catch (error) {
            box.checked = !box.checked;
            window.adminNotice.show("위치를 켜거나 끄지 못했습니다. 다시 눌러 보세요.");
        }
    });
}
