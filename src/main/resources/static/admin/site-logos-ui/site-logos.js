"use strict";

// The logos shown for a period (admin/site-logos.html): adding, changing and copying one in the dialog, which shows its
// pictures as tall as the site's header does, switching one on or off and deleting one.
const request = window.adminApi.client("../api/admin/site-logos");
const dialog = document.querySelector("#logo-dialog");
const form = document.querySelector("#logo-form");
const errors = document.querySelector("#logo-errors");
const says = form.querySelector("[data-says]");
const preview = document.querySelector("#logo-preview");
const phonePreview = document.querySelector("#logo-preview-phone");
const labels = {
    ...window.adminPeriod.labels, startsAt: "시작하는 날", endsAt: "끝나는 날",
    name: "이름", imageUpload: "PC 그림", imageFile: "PC 그림", file: "그림", phoneImageUpload: "휴대폰 그림", phoneImageFile: "휴대폰 그림",
    active: "사이트에 보이기"
};

const say = () => window.adminPeriod.say(says, period, { where: "이 로고가 나옵니다.", saved: window.adminDialogs.saved(dialog) });
const period = window.adminPeriod.start(form, say);
for (const event of ["input", "change"]) {
    form.addEventListener(event, say);
}
const checked = window.adminFormCheck.start(form, period.problems);

for (const picture of [preview, phonePreview]) {
    picture.style.height = `${picture.dataset.height}px`;
}
const uploadOf = (input, nameField, picture, status) => window.adminApi.imageUpload({
    input,
    nameField,
    preview: picture,
    status: document.querySelector(status),
    upload: body => request("images", { method: "POST", body }),
    errors,
    labels
});
const showImage = uploadOf(form.elements.imageUpload, form.elements.imageFile, preview, "#logo-status");
const showPhoneImage = uploadOf(form.elements.phoneImageUpload, form.elements.phoneImageFile, phonePreview, "#logo-phone-status");

// Without a picture of its own a phone shows the PC's, which is told in words; "PC와 같게" goes back to that.
const phoneSame = document.querySelector("#logo-phone-same");
new MutationObserver(() => {
    phoneSame.hidden = phonePreview.hidden;
    document.querySelector("#logo-phone-none").hidden = !phonePreview.hidden;
}).observe(phonePreview, { attributes: true, attributeFilter: ["hidden"] });
phoneSame.addEventListener("click", () => {
    const { phoneImageUpload, phoneImageFile } = form.elements;
    phoneImageUpload.value = "";
    phoneImageFile.value = "";
    showPhoneImage(null);
    phoneImageUpload.dispatchEvent(new Event("input", { bubbles: true })); // As if it had been emptied by hand.
    phoneImageUpload.focus();
});

const openForm = window.adminDialogs.editor({
    dialog,
    title: document.querySelector("#logo-title"),
    titles: { create: "로고 등록", edit: "로고 수정" },
    createButton: "#open-create",
    editButtons: ".edit-logo",
    errors,
    submit: document.querySelector("#logo-submit"),
    labels,
    fresh: true,
    fill(fields, data) {
        // reset() leaves hidden inputs as they were, so the uploaded names are always set here.
        fields.imageFile.value = data?.imageFile ?? "";
        fields.phoneImageFile.value = data?.phoneImageFile ?? "";
        if (data) {
            fields.name.value = data.name;
            fields.active.checked = data.active === "true";
        }
        period.fill(data?.startsAt, data?.endsAt);
        showImage(data?.imageUrl);
        showPhoneImage(data?.phoneImageUrl);
        say();
    },
    save(id, fields) {
        return checked(() => request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: {
                name: fields.name.value, imageFile: fields.imageFile.value,
                phoneImageFile: fields.phoneImageFile.value || null,
                startsAt: period.startsAt(), endsAt: period.endsAt(), active: fields.active.checked
            }
        }));
    },
    doneMessage: (fields, adding) => `로고 '${fields.name.value.trim()}'을(를) ${adding ? "등록" : "수정"}했습니다.`,
    stays: say
});

// 복사: the same logo for other days, as a holiday's of next year.
for (const button of document.querySelectorAll(".copy-logo")) {
    button.addEventListener("click", () => openForm(button.closest("tr").querySelector(".edit-logo"),
        ({ name, imageFile, imageUrl, phoneImageFile, phoneImageUrl }) => ({ name, imageFile, imageUrl, phoneImageFile, phoneImageUrl, active: "true" }), button));
}

window.adminApi.switches(".row-on", {
    save: box => request(`${box.closest("tr").dataset.id}/on`, { method: "PUT", json: { on: box.checked } }),
    what: box => `로고 '${box.dataset.name}'을(를)`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-logo",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `로고 '${name}'을(를) 삭제했습니다.`
});
