"use strict";

// The banner slots page: a slot's mouse effect is saved as soon as it is chosen (PUT ../api/admin/banner-slots/{slot}/hover);
// on failure the choice goes back.
const request = window.adminApi.client("../api/admin/banner-slots");

for (const select of document.querySelectorAll(".slot-hover")) {
    let saved = select.value;
    select.addEventListener("change", async () => {
        select.disabled = true;
        try {
            await request(`${encodeURIComponent(select.dataset.slot)}/hover`, { method: "PUT", json: { hover: select.value } });
            saved = select.value;
            window.adminNotice.show(`${select.dataset.name}의 마우스 효과를 '${select.selectedOptions[0].text}'(으)로 바꿨습니다.`);
        } catch (error) {
            select.value = saved;
            window.adminNotice.show("마우스 효과를 바꾸지 못했습니다. 다시 골라 보세요.");
        } finally {
            select.disabled = false;
            select.focus();
        }
    });
}
