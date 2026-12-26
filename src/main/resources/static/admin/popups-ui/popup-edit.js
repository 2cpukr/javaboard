"use strict";

// The popup form (admin/popup-edit.html): its picture uploaded at once, a text over it or the web editor (site-ui/editor.js
// fills the document and its text into contentDoc and content on submit, before this script sends them), and the days it is
// shown. The line above the buttons says what saving will do; then the popup is saved as JSON and the list shown again.
const form = document.querySelector("#popup-form");
const request = window.adminApi.client(form.dataset.api);
const errors = document.querySelector("#popup-errors");
const submit = document.querySelector("#popup-submit");
const labels = {
    ...window.adminPeriod.labels, startsAt: "시작하는 날", endsAt: "끝나는 날",
    name: "이름", type: "여는 방식", placement: "보일 곳", audience: "보일 사람",
    width: "너비", height: "높이", positionTop: "위에서", offsetX: "가운데에서 옆으로",
    backgroundImage: "그림", backgroundUpload: "그림", file: "그림", contentFormat: "글", content: "글", contentDoc: "글",
    linkUrl: "링크 주소", openInNewWindow: "링크를 새 창으로 열기", hideDays: "다시 보지 않기", active: "사이트에 보이기"
};

function showFormat() {
    const rich = form.elements.contentFormat.value === "RICH";
    document.querySelector("#text-fields").hidden = rich;
    document.querySelector("#rich-fields").hidden = !rich;
}

for (const radio of form.elements.contentFormat) {
    radio.addEventListener("change", showFormat);
}
showFormat();

function showFrame() {
    const strip = form.elements.type.value === "TOP_BAR";
    document.querySelector("#popup-frame").hidden = strip;
    document.querySelector("#popup-strip-note").hidden = !strip;
}

for (const radio of form.elements.type) {
    radio.addEventListener("change", showFrame);
}
showFrame();

const background = document.querySelector("#background-preview");
const removeBackground = document.querySelector("#background-remove");
const showBackground = window.adminApi.imageUpload({
    input: form.elements.backgroundUpload,
    nameField: form.elements.backgroundImage,
    preview: background,
    status: document.querySelector("#background-status"),
    upload: body => request("backgrounds", { method: "POST", body }),
    errors,
    labels
});

removeBackground.addEventListener("click", () => {
    form.elements.backgroundImage.value = "";
    form.elements.backgroundUpload.value = "";
    showBackground(null);
    form.elements.backgroundUpload.focus(); // The button is gone.
});
new MutationObserver(() => { removeBackground.hidden = background.hidden; })
    .observe(background, { attributes: true, attributeFilter: ["hidden"] });

const PLACES = { HOME: "첫 화면에 뜹니다.", ALL: "모든 페이지에 뜹니다." };
const ONLY = { ALL: "", VISITOR: " (비회원에게만)", MEMBER: " (회원에게만)" };
const period = window.adminPeriod.start(form, tell);
period.fill(form.dataset.startsAt, form.dataset.endsAt);

function tell() {
    window.adminPeriod.say(document.querySelector("#popup-actions [data-says]"), period,
        { where: PLACES[form.elements.placement.value] + ONLY[form.elements.audience.value] });
}

form.addEventListener("change", tell);
tell();

// A popup with neither a picture nor a text would be an empty box on the site. What the web editor holds, the server looks at.
function empty() {
    const { backgroundImage, contentFormat, plainText } = form.elements;
    return contentFormat.value === "TEXT" && !backgroundImage.value && !plainText.value.trim()
        ? { backgroundUpload: "그림을 올리거나 글을 적어 주세요." } : {};
}

const checked = window.adminFormCheck.start(form, () => ({ ...period.problems(), ...empty() }));
const fit = window.popupFit.start(form);
const number = value => value === "" ? null : value;

// The popup as the form has it now.
function values() {
    const rich = form.elements.contentFormat.value === "RICH";
    return {
        name: form.elements.name.value, type: form.elements.type.value,
        placement: form.elements.placement.value, audience: form.elements.audience.value,
        startsAt: period.startsAt(), endsAt: period.endsAt(),
        width: number(form.elements.width.value), height: number(form.elements.height.value),
        positionTop: number(form.elements.positionTop.value), offsetX: number(form.elements.offsetX.value),
        backgroundImage: form.elements.backgroundImage.value || null, imageFill: fit.filled(),
        contentFormat: form.elements.contentFormat.value,
        content: rich ? form.elements.content.value : form.elements.plainText.value,
        contentDoc: rich ? form.elements.contentDoc?.value ?? null : null,
        linkUrl: form.elements.linkUrl.value, openInNewWindow: form.elements.openInNewWindow.checked,
        hideDays: number(form.elements.hideDays.value),
        active: form.elements.active.checked
    };
}

window.popupPreview.start({ form, request, values, labels });

// 취소 is always in sight, so what was written is not thrown away by a slip (as in the form dialogs, dialogs.js).
let written = false;
form.addEventListener("input", () => {
    written = true;
});
document.querySelector("#popup-cancel").addEventListener("click", async event => {
    const link = event.currentTarget;
    if (written) {
        event.preventDefault();
        if (await window.askBox(link, "저장하지 않은 내용이 있습니다. 저장하지 않고 나갈까요?")) {
            window.location.assign(link.href);
        }
    }
});

form.addEventListener("submit", async event => {
    event.preventDefault();
    const id = form.dataset.id;
    submit.disabled = true;
    try {
        await checked(() => request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: values()
        }));
        window.adminNotice.goWith(form.dataset.list,
            `팝업 '${form.elements.name.value.trim()}'을(를) ${id ? "수정" : "등록"}했습니다.`);
    } catch (error) {
        window.adminApi.showErrors(errors, error, labels);
        errors.scrollIntoView({ block: "center" });
    } finally {
        submit.disabled = false;
    }
});
