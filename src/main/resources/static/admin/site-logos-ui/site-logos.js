"use strict";

// The logos shown for a period (admin/site-logos.html): adding, changing and copying one in the dialog, which shows it as
// tall as the site's header does, switching one on or off and deleting one.
const request = window.adminApi.client("../api/admin/site-logos");
const dialog = document.querySelector("#logo-dialog");
const form = document.querySelector("#logo-form");
const errors = document.querySelector("#logo-errors");
const says = form.querySelector("[data-says]");
const preview = document.querySelector("#logo-preview");
const phonePreview = document.querySelector("#logo-preview-phone");
const labels = {
    ...window.adminPeriod.labels, startsAt: "시작하는 날", endsAt: "끝나는 날",
    name: "이름", imageUpload: "그림", imageFile: "그림", file: "그림", active: "사이트에 보이기"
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
// The phone's picture is always the PC's.
new MutationObserver(() => {
    phonePreview.hidden = preview.hidden;
    if (preview.hasAttribute("src")) {
        phonePreview.src = preview.src;
    } else {
        phonePreview.removeAttribute("src");
    }
}).observe(preview, { attributes: true, attributeFilter: ["src", "hidden"] });

const showImage = window.adminApi.imageUpload({
    input: form.elements.imageUpload,
    nameField: form.elements.imageFile,
    preview,
    status: document.querySelector("#logo-status"),
    upload: body => request("images", { method: "POST", body }),
    errors,
    labels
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
        // reset() leaves hidden inputs as they were, so the uploaded name is always set here.
        fields.imageFile.value = data?.imageFile ?? "";
        if (data) {
            fields.name.value = data.name;
            fields.active.checked = data.active === "true";
        }
        period.fill(data?.startsAt, data?.endsAt);
        showImage(data?.imageUrl);
        say();
    },
    save(id, fields) {
        return checked(() => request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: {
                name: fields.name.value, imageFile: fields.imageFile.value,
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
        ({ name, imageFile, imageUrl }) => ({ name, imageFile, imageUrl, active: "true" }), button));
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
