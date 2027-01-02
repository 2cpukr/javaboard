"use strict";

// The holiday pictures shown for a period (admin/site-decorations.html): adding, changing and copying a decoration in the
// dialog, switching one on or off and deleting one.
const request = window.adminApi.client("../api/admin/site-decorations");
const dialog = document.querySelector("#decoration-dialog");
const form = document.querySelector("#decoration-form");
const errors = document.querySelector("#decoration-errors");
const says = form.querySelector("[data-says]");
const labels = {
    ...window.adminPeriod.labels, startsAt: "시작하는 날", endsAt: "끝나는 날",
    name: "이름", topImage: "맨 위 PC 그림", topPhoneImage: "맨 위 휴대폰 그림", leftImage: "왼쪽 그림", rightImage: "오른쪽 그림",
    leftDown: "왼쪽 그림의 위에서", leftAcross: "왼쪽 그림의 본문에서", rightDown: "오른쪽 그림의 위에서", rightAcross: "오른쪽 그림의 본문에서",
    file: "그림", active: "사이트에 보이기"
};

const say = () => window.adminPeriod.say(says, period, { where: "이 장식이 걸립니다.", saved: window.adminDialogs.saved(dialog) });
const period = window.adminPeriod.start(form, say);
for (const event of ["input", "change"]) {
    form.addEventListener(event, say);
}
const problems = () => {
    const { topImage, topPhoneImage, leftImage, rightImage } = form.elements;
    return {
        ...period.problems(),
        ...!topImage.value && topPhoneImage.value ? { topImage: "휴대폰 그림만 걸 수는 없습니다. PC 그림도 올려 주세요." }
            : !topImage.value && !leftImage.value && !rightImage.value ? { topImage: "맨 위나 본문 양옆 가운데 한 곳은 그림을 올려 주세요." } : {}
    };
};
const checked = window.adminFormCheck.start(form, problems);

// Each place of the form: fill(image, url) shows what is stored there, or nothing.
const slots = [...form.querySelectorAll(".picture-slot")].map(slot => {
    const input = slot.querySelector("[type=file]");
    const nameField = slot.querySelector("[type=hidden]");
    const preview = slot.querySelector("img");
    const remove = slot.querySelector(".picture-remove");
    const show = window.adminApi.imageUpload({
        input, nameField, preview, status: slot.querySelector("[role=status]"),
        upload: body => request(`images/${slot.dataset.place}`, { method: "POST", body }),
        errors, labels
    });
    new MutationObserver(() => {
        remove.hidden = preview.hidden;
        drawing.draw();
    }).observe(preview, { attributes: true, attributeFilter: ["hidden", "src"] });
    const fill = (image, url) => {
        nameField.value = image ?? ""; // reset() leaves hidden inputs as they were.
        show(url);
    };
    remove.addEventListener("click", () => {
        input.value = "";
        fill();
        input.dispatchEvent(new Event("input", { bubbles: true })); // As if it had been emptied by hand.
        input.focus();
    });
    return { name: slot.dataset.slot, fill, image: () => nameField.value || null, url: () => preview.hidden ? null : preview.src };
});
const PLACES = ["leftDown", "leftAcross", "rightDown", "rightAcross"];
const places = Object.fromEntries(["left", "right"].map(name =>
    [name, { down: form.elements[`${name}Down`], across: form.elements[`${name}Across`] }]));
const drawing = window.decorationPreview.start(dialog, {
    pictures: () => Object.fromEntries(slots.map(({ name, url }) => [name, url()])),
    places,
    moved: () => form.dispatchEvent(new Event("input", { bubbles: true })) // As if typed.
});
PLACES.forEach(name => form.elements[name].addEventListener("input", drawing.draw));

const openForm = window.adminDialogs.editor({
    dialog,
    title: document.querySelector("#decoration-title"),
    titles: { create: "명절 장식 등록", edit: "명절 장식 수정" },
    createButton: "#open-create",
    editButtons: ".edit-decoration",
    errors,
    submit: document.querySelector("#decoration-submit"),
    labels,
    fresh: true,
    fill(fields, data) {
        slots.forEach(({ name, fill }) => fill(data?.[`${name}Image`], data?.[`${name}Url`]));
        if (data) {
            fields.name.value = data.name;
            fields.active.checked = data.active === "true";
            PLACES.forEach(name => { fields[name].value = data[name] ?? ""; });
        }
        period.fill(data?.startsAt, data?.endsAt);
        say();
        drawing.open();
    },
    save(id, fields) {
        return checked(() => request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: {
                name: fields.name.value, ...Object.fromEntries(slots.map(({ name, image }) => [`${name}Image`, image()])),
                ...Object.fromEntries(PLACES.map(name => [name, fields[name].value === "" ? null : Number(fields[name].value)])),
                startsAt: period.startsAt(), endsAt: period.endsAt(), active: fields.active.checked
            }
        }));
    },
    doneMessage: (fields, adding) => `명절 장식 '${fields.name.value.trim()}'을(를) ${adding ? "등록" : "수정"}했습니다.`,
    stays: say
});

// 복사: the same decoration for other days, as a holiday's of next year.
for (const button of document.querySelectorAll(".copy-decoration")) {
    button.addEventListener("click", () => openForm(button.closest("tr").querySelector(".edit-decoration"),
        data => ({ ...data, startsAt: "", endsAt: "", active: "true" }), button));
}

window.adminApi.switches(".row-on", {
    save: box => request(`${box.closest("tr").dataset.id}/on`, { method: "PUT", json: { on: box.checked } }),
    what: box => `명절 장식 '${box.dataset.name}'을(를)`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-decoration",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `명절 장식 '${name}'을(를) 삭제했습니다.`
});
