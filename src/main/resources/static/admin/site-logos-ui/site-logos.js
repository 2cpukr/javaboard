"use strict";

// The logos shown for a period (admin/site-logos.html): adding, changing and copying one in the dialog, which shows its
// pictures as tall as the site's header does, switching one on or off and deleting one; and the
// pictures of the site's own logo, in a dialog of their own.
const request = window.adminApi.client("../api/admin/site-logos");
const dialog = document.querySelector("#logo-dialog");
const form = document.querySelector("#logo-form");
const errors = document.querySelector("#logo-errors");
const says = form.querySelector("[data-says]");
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

/**
 * The pictures of a dialog's form (admin/logo-picture), as tall as the site's header draws them. Without one the box says
 * what shows instead, and its clear button goes back to that. Returns fill(data), and sent(): what is saved of them.
 */
function pictures(holder, errorBox) {
    const fields = holder.elements;
    const shows = [...holder.querySelectorAll("[data-logo-picture]")].map(box => {
        const field = box.dataset.logoPicture;
        const input = fields[`${field}Upload`];
        const nameField = fields[`${field}File`];
        const preview = box.querySelector("img");
        const clear = box.querySelector("[data-logo-clear]");
        const none = box.querySelector("[data-logo-none]");
        preview.style.height = `${preview.dataset.height}px`;
        const show = window.adminApi.imageUpload({
            input,
            nameField,
            preview,
            status: box.querySelector("[role=status]"),
            upload: body => request("images", { method: "POST", body }),
            errors: errorBox,
            labels
        });
        if (clear) {
            new MutationObserver(() => {
                clear.hidden = preview.hidden;
                none.hidden = !preview.hidden;
            }).observe(preview, { attributes: true, attributeFilter: ["hidden"] });
            clear.addEventListener("click", () => {
                input.value = "";
                nameField.value = "";
                show(null);
                input.dispatchEvent(new Event("input", { bubbles: true })); // As if it had been emptied by hand.
                input.focus();
            });
        }
        // reset() leaves hidden inputs as they were, so the uploaded names are always set here.
        return data => {
            nameField.value = data?.[`${field}File`] ?? "";
            show(data?.[`${field}Url`]);
        };
    });
    return {
        fill: data => shows.forEach(show => show(data)),
        sent: () => ({ imageFile: fields.imageFile.value || null, phoneImageFile: fields.phoneImageFile.value || null })
    };
}
const logoPictures = pictures(form, errors);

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
        if (data) {
            fields.name.value = data.name ?? "";
            fields.active.checked = data.active === "true";
        }
        period.fill(data?.startsAt, data?.endsAt);
        logoPictures.fill(data);
        say();
    },
    save(id, fields) {
        return checked(() => request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: {
                name: fields.name.value, ...logoPictures.sent(),
                startsAt: period.startsAt(), endsAt: period.endsAt(), active: fields.active.checked
            }
        }));
    },
    doneMessage: (fields, adding) => `로고 '${fields.name.value.trim()}'을(를) ${adding ? "등록" : "수정"}했습니다.`,
    stays: say
});

const picturesOf = ({ imageFile, imageUrl, phoneImageFile, phoneImageUrl }) =>
    ({ imageFile, imageUrl, phoneImageFile, phoneImageUrl, active: "true" });

// 복사: the same logo for other days, as a holiday's of next year.
for (const button of document.querySelectorAll(".copy-logo")) {
    button.addEventListener("click", () => openForm(button.closest("tr").querySelector(".edit-logo"),
        data => ({ name: data.name, ...picturesOf(data) }), button));
}

// The site's own logo: its pictures alone are changed, and a copy of it is a logo like any other, under a name of its own.
const ownForm = document.querySelector("#own-logo-form");
const ownErrors = document.querySelector("#own-logo-errors");
const ownPictures = pictures(ownForm, ownErrors);
window.adminDialogs.editor({
    dialog: document.querySelector("#own-logo-dialog"),
    title: document.querySelector("#own-logo-title"),
    titles: { edit: "기본 로고 수정" },
    editButtons: "#edit-own-logo",
    errors: ownErrors,
    submit: document.querySelector("#own-logo-submit"),
    labels,
    fill: (fields, data) => ownPictures.fill(data),
    save: async id => {
        await request(id, { method: "PUT", json: ownPictures.sent() });
        return { id };
    },
    doneMessage: () => "기본 로고를 수정했습니다.",
    stays: () => {}
});
document.querySelector("#copy-own-logo")?.addEventListener("click", ({ currentTarget }) => openForm(null,
    (none, page) => picturesOf(page.querySelector("#edit-own-logo").dataset), currentTarget));

window.adminApi.switches(".row-on", {
    save: box => request(`${box.closest("tr").dataset.id}/on`, { method: "PUT", json: { on: box.checked } }),
    what: box => `로고 '${box.dataset.name}'을(를)`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-logo",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `로고 '${name}'을(를) 삭제했습니다.`
});
