"use strict";

// The popup form (admin/popup-edit.html): its picture uploaded at once, a text over it or the web editor (site-ui/editor.js),
// and the days it is shown. The line above the buttons says what saving will do. The popup is saved as JSON and the page
// stays, from then on as the one of that popup; 닫기 leads to the list, at its row. One that was saved elsewhere meanwhile
// is not saved over.
const form = document.querySelector("#popup-form");
const request = window.adminApi.client(form.dataset.api);
const errors = document.querySelector("#popup-errors");
const submit = document.querySelector("#popup-submit");
const actions = document.querySelector("#popup-actions");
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
// A picture is there once its upload is done, without an event.
new MutationObserver(() => {
    removeBackground.hidden = background.hidden;
    tell();
}).observe(background, { attributes: true, attributeFilter: ["src", "hidden"] });

const PLACES = { HOME: "첫 화면에 뜹니다.", ALL: "모든 페이지에 뜹니다." };
const ONLY = { ALL: "", VISITOR: " (비회원에게만)", MEMBER: " (회원에게만)" };
const period = window.adminPeriod.start(form, tell);
period.fill(form.dataset.startsAt, form.dataset.endsAt);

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
    const { content, contentDoc } = form.elements;
    return {
        name: form.elements.name.value, type: form.elements.type.value,
        placement: form.elements.placement.value, audience: form.elements.audience.value,
        startsAt: period.startsAt(), endsAt: period.endsAt(),
        width: number(form.elements.width.value), height: number(form.elements.height.value),
        positionTop: number(form.elements.positionTop.value), offsetX: number(form.elements.offsetX.value),
        backgroundImage: form.elements.backgroundImage.value || null, imageFill: fit.filled(),
        contentFormat: form.elements.contentFormat.value,
        content: rich ? content.value : form.elements.plainText.value,
        contentDoc: rich ? content.javaboardDoc?.() ?? contentDoc.value : null,
        linkUrl: form.elements.linkUrl.value, openInNewWindow: form.elements.openInNewWindow.checked,
        hideDays: number(form.elements.hideDays.value),
        active: form.elements.active.checked
    };
}

const preview = window.popupPreview.start({ form, request, values, labels });
window.adminDialogs.page(actions, () => JSON.stringify(values()), save);

function tell() {
    window.adminDialogs.tell(actions);
    window.adminPeriod.say(actions.querySelector("[data-says]"), period, {
        where: PLACES[form.elements.placement.value] + ONLY[form.elements.audience.value],
        saved: window.adminDialogs.saved(actions)
    });
}

for (const type of ["input", "change"]) {
    // The days tell by themselves, once one is written in full (period.js).
    form.addEventListener(type, event => event.target.closest("[data-period]") || tell());
}
// The editor tells of its changes on its hidden text box, which does not bubble.
form.elements.content.addEventListener("input", tell);
tell();

// Saved for the first time, the page is that popup's: saving again changes it, and so does the page loaded again.
function isFor(popup) {
    if (!form.dataset.id) {
        form.dataset.id = popup.id;
        history.replaceState(null, "", `${form.dataset.list}/${encodeURIComponent(popup.id)}/edit`);
        const title = document.querySelector("h1");
        document.title = document.title.replace(title.textContent, "팝업 수정");
        title.textContent = "팝업 수정";
    }
    tell();
}

/** Resolves to what the list tells of it, or to "" when it was not saved. */
async function save() {
    errors.hidden = true;
    submit.disabled = true;
    const adding = !form.dataset.id;
    try {
        await window.adminApi.uploaded(form);
        const told = await window.adminDialogs.stay(actions, {
            submit,
            save() {
                const { id } = form.dataset;
                return checked(async () => {
                    if (id) {
                        await window.adminApi.requireDrawn(form, { again: "닫고 목록에서 다시 열면" });
                    }
                    return request(id ? encodeURIComponent(id) : "", { method: id ? "PUT" : "POST", json: values() });
                });
            },
            after: isFor,
            message: popup => `팝업 '${popup.name}'을(를) ${adding ? "등록" : "수정"}했습니다.`
        });
        // Not in after(): the form can be written in meanwhile, which would count as saved.
        await window.adminApi.drawnAnew(form);
        return told;
    } catch (error) {
        preview?.close(); // What is wrong with the form is said there.
        window.adminApi.showErrors(errors, error, labels);
        if (!errors.hidden) {
            errors.scrollIntoView({ block: "center" });
        }
        return "";
    } finally {
        submit.disabled = false;
        if (document.activeElement === document.body) {
            submit.focus(); // The button lost it while it was off.
        }
    }
}

form.addEventListener("submit", event => {
    event.preventDefault();
    save();
});
