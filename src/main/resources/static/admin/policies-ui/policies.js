"use strict";

// The policies page: each document's form saves its draft through PUT ../api/admin/policies/{id} (only administrators
// see it) and "게시" publishes it (POST .../publish: at once or from a day), saving it first. Published and scheduled
// versions are read in a dialog; the current one takes a typo fix below its row (POST .../typo), an earlier one can be deleted and a
// scheduled one taken back. The
// counter shows the text's length as it is typed. A text that was saved elsewhere since it was read is not saved over.
const request = window.adminApi.client("../api/admin/policies");

// One document at a time, chosen by the tabs.
const policyTabs = window.adminTabs.attach({
    nav: document.querySelector("#policy-tabs"),
    sections: document.querySelectorAll(".policy-document"),
    idOf: section => section.dataset.policyId,
    address: true
});

// Text typed but not saved survives the reload after a save of another document (or of anything else here): it is
// kept in this browser tab while the page goes away and put back once, unless another draft was saved meanwhile.
const unsavedKey = "policy-unsaved";
const unsaved = (() => {
    const kept = JSON.parse(sessionStorage.getItem(unsavedKey) ?? "{}");
    sessionStorage.removeItem(unsavedKey);
    return kept;
})();
const savedTexts = new Map();
window.addEventListener("pagehide", () => {
    const texts = {};
    for (const [content, saved] of savedTexts) {
        if (content.value !== saved) {
            texts[content.form.dataset.policyId] = { text: content.value, over: saved };
        }
    }
    if (Object.keys(texts).length > 0) {
        sessionStorage.setItem(unsavedKey, JSON.stringify(texts));
    }
});

const publishDialog = document.querySelector("#publish-dialog");
const publishForm = document.querySelector("#publish-form");
const publishTitle = document.querySelector("#publish-title");
const publishHelp = document.querySelector("#publish-help");
const publishErrors = document.querySelector("#publish-errors");
const publishConfirm = document.querySelector("#publish-confirm");
let publishing = null;

const publishHelpText = () => {
    const when = publishForm.elements.when.value;
    if (when === "day") {
        const day = publishForm.elements.effectiveDate.value || "고른 날";
        return `${day} 0시(사이트 시간대)까지는 지금 공식본이 그대로 보이고, 공개 화면 위에 바뀌는 날과 "새 문서 보기"가 붙어요. 그날이 되면 새 문서가 공식본이 되고 지금 공식본은 이전 버전으로 넘어가요. 변경 안내 공지 글은 따로 써 주세요.`;
    }
    return publishing.form.dataset.published === "true"
        ? "초안이 바로 공식 문서가 되고, 지금 공식본은 이전 버전으로 남아요. 변경 안내 공지 글은 따로 써 주세요."
        : "초안이 바로 공식 문서가 되어 공개 화면에 나와요.";
};
publishForm.addEventListener("change", () => {
    publishHelp.textContent = publishHelpText();
});

const outdated = { again: "쓰던 글을 복사해 두고 화면을 새로 고치면" }; // It is not put back over another draft.

const saveDraft = async form => {
    const content = form.elements.content;
    const text = content.value;
    await window.adminApi.requireDrawn(form, outdated);
    await request(form.dataset.policyId, { method: "PUT", json: { content: text } });
    savedTexts.set(content, text);
};

for (const form of document.querySelectorAll(".policy-form")) {
    const id = form.dataset.policyId;
    const content = form.elements.content;
    const count = form.querySelector(".policy-count");
    const errors = document.querySelector(`#policy-${id}-errors`);
    const save = form.querySelector(".policy-save");

    const mark = policyTabs.tab(id).querySelector(".policy-tab-unsaved");
    savedTexts.set(content, content.defaultValue);
    if (unsaved[id]?.over === content.defaultValue) {
        content.value = unsaved[id].text;
    }

    const showState = () => {
        count.textContent = content.value.length.toLocaleString("ko-KR");
        mark.hidden = content.value === savedTexts.get(content);
    };
    content.addEventListener("input", showState);
    showState();

    form.addEventListener("submit", async event => {
        event.preventDefault();
        save.disabled = true;
        errors.replaceChildren();
        errors.hidden = true;
        try {
            await saveDraft(form);
            window.adminNotice.reloadWith(`${form.dataset.title} 초안을 저장했습니다. 공개 화면은 게시해야 바뀝니다.`);
        } catch (error) {
            window.adminApi.showErrors(errors, error, { content: "본문" });
            save.disabled = false;
        }
    });

    form.querySelector(".policy-publish").addEventListener("click", () => {
        publishing = { form };
        publishTitle.textContent = `${form.dataset.title} 게시`;
        publishForm.reset();
        publishHelp.textContent = publishHelpText();
        publishErrors.replaceChildren();
        publishErrors.hidden = true;
        window.adminDialogs.open(publishDialog);
    });
}

publishForm.addEventListener("submit", async event => {
    event.preventDefault();
    const when = publishForm.elements.when.value;
    const day = publishForm.elements.effectiveDate.value;
    if (when === "day" && !day) {
        window.adminApi.showErrors(publishErrors, { status: 400, message: "시행일을 고르세요.", fields: { effectiveDate: "시행일을 고르세요." } });
        return;
    }
    publishConfirm.disabled = true;
    publishErrors.hidden = true;
    try {
        await saveDraft(publishing.form);
        await window.adminApi.drawnAnew(publishing.form); // Publishing may be refused: the draft is saved then.
        await request(`${publishing.form.dataset.policyId}/publish`, {
            method: "POST",
            json: { effectiveDate: when === "day" ? day : null }
        });
        const title = publishing.form.dataset.title;
        window.adminDialogs.finish(publishDialog, when === "day" ? `${title}을(를) ${day}부터 시행하도록 예약했습니다.`
            : `${title}을(를) 게시했습니다.`);
    } catch (error) {
        window.adminApi.showErrors(publishErrors, error, { content: "본문", effectiveDate: "시행일" });
        publishConfirm.disabled = false;
    }
});

// A typo fix: "오타 수정" opens the official text (GET .../official, not the draft) below the current version's row;
// "오타 수정 저장" replaces the official text with it (POST .../typo). The draft above stays as it is.
for (const button of document.querySelectorAll(".policy-typo")) {
    const typoForm = document.querySelector(`#${button.getAttribute("aria-controls")}`);
    const typoText = typoForm.elements.content;
    const typoErrors = typoForm.querySelector("[role=alert]");
    const typoSave = typoForm.querySelector(".policy-typo-save");
    const readOfficial = async () => (await request(`${button.dataset.id}/official`)).content;
    let official = null; // The text the box was filled with.
    const close = () => {
        typoForm.hidden = true;
        button.setAttribute("aria-expanded", "false");
    };
    button.addEventListener("click", async () => {
        if (!typoForm.hidden) {
            close();
            return;
        }
        button.disabled = true;
        try {
            official = await readOfficial();
            typoText.value = official;
            typoErrors.hidden = true;
            typoForm.hidden = false;
            button.setAttribute("aria-expanded", "true");
            typoText.focus();
        } catch (error) {
            window.adminNotice.show("게시된 문서를 불러오지 못했습니다. 다시 눌러 보세요.");
        } finally {
            button.disabled = false;
        }
    });
    typoForm.querySelector(".policy-typo-close").addEventListener("click", close);
    typoForm.addEventListener("submit", async event => {
        event.preventDefault();
        typoSave.disabled = true;
        typoErrors.hidden = true;
        try {
            window.adminApi.requireSame(official, await readOfficial(), outdated);
            await request(`${button.dataset.id}/typo`, { method: "POST", json: { content: typoText.value } });
            window.adminNotice.reloadWith(`${typoForm.dataset.title}의 오타를 고쳤습니다. 초안은 그대로입니다.`);
        } catch (error) {
            window.adminApi.showErrors(typoErrors, error, { content: "본문" });
            typoSave.disabled = false;
        }
    });
}

// A version's text in a dialog (earlier versions and the scheduled one).
const versionDialog = document.querySelector("#version-dialog");
for (const button of document.querySelectorAll(".policy-version-view")) {
    button.addEventListener("click", async () => {
        button.disabled = true;
        try {
            const version = await request(`${button.dataset.policyId}/versions/${button.dataset.id}`);
            document.querySelector("#version-title").textContent = version.title;
            document.querySelector("#version-period").textContent = version.scheduled
                ? `${version.from}부터 시행 (예약)` : `게시일 ${version.from}`;
            document.querySelector("#version-content").textContent = version.content || "(빈 본문)";
            versionDialog.showModal();
        } catch (error) {
            window.adminNotice.show("버전을 불러오지 못했습니다. 다시 눌러 보세요.");
        } finally {
            button.disabled = false;
        }
    });
}

window.adminDialogs.confirmDelete({
    buttons: ".policy-version-delete",
    action: id => request(id, { method: "DELETE" }),
    doneMessage: name => `${name} 버전을 삭제했습니다.`
});

window.adminDialogs.confirmEach({
    buttons: ".policy-schedule-cancel",
    dialog: document.querySelector("#cancel-dialog"),
    name: document.querySelector("#cancel-name"),
    nameKey: "name",
    errors: document.querySelector("#cancel-errors"),
    confirm: document.querySelector("#cancel-confirm"),
    action: id => request(`${id}/scheduled`, { method: "DELETE" }),
    doneMessage: name => `${name}의 예약을 취소했습니다.`
});

// An optional agreement's "사용" switch is saved as soon as it changes; on failure it goes back.
for (const box of document.querySelectorAll(".policy-enabled")) {
    const id = box.dataset.policyId;
    const errors = document.querySelector(`#policy-${id}-enabled-errors`);
    box.addEventListener("change", async () => {
        box.disabled = true;
        errors.replaceChildren();
        errors.hidden = true;
        try {
            const saved = await request(`${id}/enabled`, { method: "PUT", json: { enabled: box.checked } });
            box.checked = saved.enabled;
            window.adminNotice.show(`${saved.title}을(를) ${saved.enabled ? "사용합니다" : "사용하지 않습니다"}.`);
        } catch (error) {
            box.checked = !box.checked;
            window.adminApi.showErrors(errors, error, { enabled: "사용" });
        } finally {
            box.disabled = false;
        }
    });
}

// The ways members may choose to receive marketing information: saved as soon as a box changes (at least one stays
// ticked), all of them at once, unless they were changed elsewhere since; on failure the boxes go back to what was saved.
const channelBoxes = [...document.querySelectorAll(".marketing-channel")];
const channelErrors = document.querySelector("#marketing-channels-errors");
const channelsOn = page => [...page.querySelectorAll(".marketing-channel")].map(box => ({ id: box.value, chosen: box.defaultChecked }));
const showSavedChannels = saved => {
    for (const box of channelBoxes) {
        box.checked = saved.some(channel => channel.id === box.value && channel.chosen);
    }
};
let savedChannels = channelsOn(document);
for (const box of channelBoxes) {
    box.addEventListener("change", async () => {
        channelErrors.replaceChildren();
        channelErrors.hidden = true;
        const channels = channelBoxes.filter(other => other.checked).map(other => other.value);
        channelBoxes.forEach(other => { other.disabled = true; });
        try {
            const page = await window.adminApi.pageNow();
            if (page) {
                window.adminApi.requireSame(savedChannels, channelsOn(page));
            }
            savedChannels = (await request("marketing/channels", { method: "PUT", json: { channels } }))
                .map(({ id, chosen }) => ({ id, chosen }));
            window.adminNotice.show("마케팅 정보를 받을 방법을 저장했습니다.");
        } catch (error) {
            window.adminApi.showErrors(channelErrors, error, { channels: "받을 방법" });
        } finally {
            showSavedChannels(savedChannels);
            channelBoxes.forEach(other => { other.disabled = false; });
        }
    });
}
