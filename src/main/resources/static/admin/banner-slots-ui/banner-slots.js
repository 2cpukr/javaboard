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
        const { sold } = select.dataset;
        if (sold && select.value === "false" && !await window.askBox(select, `${sold} 맨 앞 하나만 고정하면 나머지는 안 나옵니다. 바꿀까요?`)) {
            select.value = saved;
            return;
        }
        try {
            await save(select, "turns", { turns: select.value === "true" });
            window.adminNotice.reloadWith(`${select.dataset.name}에 배너가 여러 개면 '${select.selectedOptions[0].text}' 나옵니다.`);
        } catch (error) {
            select.value = saved;
            window.adminNotice.show("보이는 방법을 바꾸지 못했습니다. 다시 골라 보세요.");
        }
    });
}

// The numbers of banners showing now change with it.
window.adminApi.switches(".slot-on", {
    asks: box => box.checked || !box.dataset.sold || window.askBox(box, `${box.dataset.sold} 끄면 그 광고도 안 나옵니다. 끌까요?`),
    save: box => save(box, "on", { on: box.checked }),
    what: box => `${box.dataset.name} 위치를`
});

const blockedForm = document.querySelector("#blocked-form");
window.adminApi.saveForm(blockedForm, {
    errors: document.querySelector("#blocked-errors"),
    labels: { text: "부탁 문구" },
    send: () => request("blocked-notice", { method: "PUT", json: { text: blockedForm.elements.text.value } }),
    done: () => blockedForm.elements.text.value.trim() ? "부탁 문구를 저장했습니다." : "이제 부탁 문구가 나오지 않습니다."
});
