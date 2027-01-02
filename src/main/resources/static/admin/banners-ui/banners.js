"use strict";

const request = window.adminApi.client("../api/admin/banners");
const form = document.querySelector("#banner-form");
const errors = document.querySelector("#banner-errors");
const labels = {
    ...window.adminPeriod.labels, startsAt: "시작하는 날", endsAt: "끝나는 날",
    groupIds: "배너 그룹", name: "이름", type: "유형", imageUpload: "이미지", imageFile: "이미지", file: "이미지", imageAlt: "이미지 설명",
    linkUrl: "링크 주소", adsenseClient: "게시자 ID", adsenseSlot: "광고 단위 ID", device: "보일 기기",
    sortOrder: "정렬 순서", share: "노출 비율", active: "사이트에 보이기"
};

// Shows the fields of the chosen type only.
function showTypeFields() {
    const image = form.elements.type.value === "IMAGE";
    document.querySelector("#image-fields").hidden = !image;
    document.querySelector("#adsense-fields").hidden = image;
}

for (const radio of form.elements.type) {
    radio.addEventListener("change", showTypeFields);
}

// Uploads a chosen image at once; the banner is saved with the name the server gives it.
const showImage = window.adminApi.imageUpload({
    input: form.elements.imageUpload,
    nameField: form.elements.imageFile,
    preview: document.querySelector("#image-preview"),
    status: document.querySelector("#image-status"),
    upload: body => request("images", { method: "POST", body }),
    errors,
    labels
});

const places = window.bannerPlaces.start(document.querySelector("#banner-dialog"), form);
const checked = window.adminFormCheck.start(form, () => ({ ...places.period.problems(),
    ...places.groups().length ? {} : { groupIds: "하나 이상 골라 주세요." } }));

const openForm = window.adminDialogs.editor({
    dialog: document.querySelector("#banner-dialog"),
    title: document.querySelector("#banner-title"),
    titles: { create: "배너 등록", edit: "배너 수정" },
    createButton: "#open-create",
    editButtons: ".edit-banner",
    errors,
    submit: document.querySelector("#banner-submit"),
    labels,
    fresh: true,
    fill(fields, data, page) {
        places.take(page);
        // reset() leaves hidden inputs as they were, so the uploaded name is always set here.
        fields.imageFile.value = data?.imageFile ?? "";
        if (data) {
            places.tick(data.groupIds.split(","));
            fields.name.value = data.name;
            fields.type.value = data.type;
            fields.imageAlt.value = data.imageAlt ?? "";
            fields.linkUrl.value = data.linkUrl ?? "";
            fields.openInNewWindow.checked = data.newWindow === "true";
            fields.adsenseClient.value = data.adsenseClient ?? "";
            fields.adsenseSlot.value = data.adsenseSlot ?? "";
            fields.device.value = data.device;
            fields.sortOrder.value = data.sortOrder;
            fields.share.value = data.share;
            fields.active.checked = data.active === "true";
        }
        places.period.fill(data?.startsAt, data?.endsAt);
        showImage(data?.imageUrl);
        showTypeFields();
        places.open(data?.id ?? null);
    },
    save(id, fields) {
        const image = fields.type.value === "IMAGE";
        return checked(() => request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: {
                groupIds: places.groups(), name: fields.name.value, type: fields.type.value,
                imageFile: image ? fields.imageFile.value : null, imageAlt: image ? fields.imageAlt.value : null,
                linkUrl: image ? fields.linkUrl.value : null, openInNewWindow: image && fields.openInNewWindow.checked,
                adsenseClient: image ? null : fields.adsenseClient.value, adsenseSlot: image ? null : fields.adsenseSlot.value,
                device: fields.device.value, startsAt: places.period.startsAt(), endsAt: places.period.endsAt(),
                sortOrder: fields.sortOrder.value, share: fields.share.value, active: fields.active.checked
            }
        }));
    },
    doneMessage: (fields, adding) => `배너 '${fields.name.value.trim()}'을(를) ${adding ? "등록" : "수정"}했습니다.`,
    stays: banner => places.saved(banner.id)
});

// 복사: a new banner like that one in its groups, link and device. Its name, picture and days are its own.
for (const button of document.querySelectorAll(".copy-banner")) {
    button.addEventListener("click", () => {
        openForm(button.closest("tr").querySelector(".edit-banner"),
            ({ groupIds, type, linkUrl, newWindow, adsenseClient, adsenseSlot, device, sortOrder, share }) =>
                ({ groupIds, type, linkUrl, newWindow, adsenseClient, adsenseSlot, device, sortOrder, share, name: "", active: "true" }), button);
    });
}

window.adminApi.switches(".row-on", {
    save: box => request(`${box.closest("tr").dataset.id}/on`, { method: "PUT", json: { on: box.checked } }),
    what: box => `배너 '${box.dataset.name}'을(를)`
});

// The buttons above the list show every banner or those that stand so. The choice is kept in the address, for when the
// page is loaded again; the banner it is loaded for is in the list even if it stands otherwise now.
const showButtons = [...document.querySelectorAll("[data-show]")];

function showOnly(status, also = null) {
    for (const button of showButtons) {
        button.setAttribute("aria-pressed", String(button.dataset.show === status));
    }
    for (const row of document.querySelectorAll(".banner-row")) {
        row.hidden = status !== "" && row.dataset.status !== status && row.dataset.id !== also;
    }
    history.replaceState(null, "", window.location.pathname + window.location.search + (status && `#${status}`));
}

showButtons.forEach(button => button.addEventListener("click", () => showOnly(button.dataset.show)));
showOnly(showButtons.find(button => !button.disabled && `#${button.dataset.show}` === window.location.hash)?.dataset.show ?? "",
    window.adminNotice.row);

// A banner in several groups goes from all of them, which the dialog says before it opens.
for (const button of document.querySelectorAll(".delete-banner")) {
    button.addEventListener("click", () => {
        const { groups = "" } = button.dataset;
        document.querySelector("#delete-groups").textContent = groups;
        document.querySelector("#delete-many").hidden = !groups;
        document.querySelector("#delete-one").hidden = Boolean(groups);
    });
}

window.adminDialogs.confirmDelete({
    buttons: ".delete-banner",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `배너 '${name}'을(를) 삭제했습니다.`
});

const settingsForm = document.querySelector("#settings-form");
window.adminApi.saveForm(settingsForm, {
    errors: document.querySelector("#settings-errors"),
    labels: { flushSeconds: "주기" },
    send: () => request("settings", { method: "PUT", json: { flushSeconds: settingsForm.elements.flushSeconds.value } }),
    done: saved => `통계 반영 주기를 ${saved.flushSeconds}초로 저장했습니다.`
});
