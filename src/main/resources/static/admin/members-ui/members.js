"use strict";

const request = window.adminApi.client("../api/admin/members");
const createDialog = document.querySelector("#create-dialog");
const createForm = document.querySelector("#create-form");
const createErrors = document.querySelector("#create-errors");
const createSubmit = document.querySelector("#create-submit");
const infoDialog = document.querySelector("#info-dialog");
const infoForm = document.querySelector("#info-form");
const infoErrors = document.querySelector("#info-errors");
const infoSubmit = document.querySelector("#info-submit");
const infoUsername = document.querySelector("#info-username");
const groupsDialog = document.querySelector("#groups-dialog");
const groupsForm = document.querySelector("#groups-form");
const groupsErrors = document.querySelector("#groups-errors");
const groupsSubmit = document.querySelector("#groups-submit");
const groupsUsername = document.querySelector("#groups-username");
const bulkDialog = document.querySelector("#bulk-level-dialog");
const bulkForm = document.querySelector("#bulk-level-form");
const bulkErrors = document.querySelector("#bulk-level-errors");
const bulkSubmit = document.querySelector("#bulk-level-submit");
const fieldLabels = {
    username: "아이디", nickname: "닉네임", email: "이메일", password: "비밀번호", groupCodes: "회원그룹", status: "상태",
    level: "레벨", from: "레벨", to: "바꿀 레벨", bio: "자기소개", signature: "서명"
};
let infoLevel = null;
let groupsTargetId = null;
let infoTargetId = null;
let infoBefore = null;
let groupsBefore = null;

function showErrors(box, error) {
    window.adminApi.showErrors(box, error, fieldLabels);
}

function checkedGroups(form) {
    return [...form.querySelectorAll("input[name=groupCodes]:checked")].map(input => input.value);
}

function reloadWith(message) {
    window.adminNotice.reloadWith(message);
}

document.querySelector("#open-create").addEventListener("click", () => {
    createForm.reset();
    createErrors.hidden = true;
    createDialog.showModal();
});

createForm.addEventListener("submit", async event => {
    event.preventDefault();
    const fields = createForm.elements;
    createSubmit.disabled = true;
    try {
        await request("", {
            method: "POST",
            json: {
                username: fields.username.value,
                nickname: fields.nickname.value,
                email: fields.email.value,
                password: fields.password.value,
                groupCodes: checkedGroups(createForm)
            }
        });
        fields.password.value = "";
        reloadWith(`회원 '${fields.username.value.trim().toLowerCase()}'을(를) 등록했습니다.`);
    } catch (error) {
        showErrors(createErrors, error);
    } finally {
        createSubmit.disabled = false;
    }
});

for (const button of document.querySelectorAll(".edit-info")) {
    // The list shows the member masked: their details come from "정보 조회" (window.memberInfo, audited), as the
    // form needs them whole.
    button.addEventListener("click", async () => {
        if (button.disabled) {
            return;
        }
        button.disabled = true;
        let info;
        try {
            info = await window.memberInfo.fetch(`${encodeURIComponent(button.dataset.id)}/info`);
        } catch (error) {
            window.alert(error.status ? error.message : window.adminApi.connectionError);
            return;
        } finally {
            button.disabled = false;
        }
        infoTargetId = button.dataset.id;
        infoUsername.textContent = info.username;
        infoForm.reset();
        infoForm.elements.nickname.value = info.nickname ?? "";
        infoForm.elements.email.value = info.email ?? "";
        // What the dialog opened with: the server saves only the fields changed here (another administrator's
        // change to the others stays) and refuses a field someone else changed meanwhile.
        infoBefore = { nickname: info.nickname ?? "", email: info.email ?? "" };
        infoForm.elements.level.value = button.dataset.level;
        infoLevel = button.dataset.level;
        infoErrors.hidden = true;
        window.memberProfile.load(infoTargetId);
        window.memberAccount.load(infoTargetId);
        infoDialog.showModal();
    });
}

infoForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!infoTargetId) {
        return;
    }
    const fields = infoForm.elements;
    infoSubmit.disabled = true;
    try {
        await request(encodeURIComponent(infoTargetId), {
            method: "PUT",
            json: {
                nickname: fields.nickname.value, email: fields.email.value, password: fields.password.value,
                nicknameBefore: infoBefore.nickname, emailBefore: infoBefore.email
            }
        });
        fields.password.value = "";
        await window.memberProfile.save(infoTargetId);
        await window.memberAccount.save(infoTargetId);
        if (fields.level.value !== infoLevel) {
            await request(`${encodeURIComponent(infoTargetId)}/level`, { method: "PATCH", json: { level: Number(fields.level.value) } });
        }
        reloadWith(`회원 '${infoUsername.textContent}'의 정보를 수정했습니다.`);
    } catch (error) {
        showErrors(infoErrors, error);
    } finally {
        infoSubmit.disabled = false;
    }
});

for (const button of document.querySelectorAll(".edit-groups")) {
    button.addEventListener("click", () => {
        if (button.disabled) {
            return;
        }
        groupsTargetId = button.dataset.id;
        groupsUsername.textContent = button.dataset.username;
        const current = (button.dataset.groups ?? "").split(",").filter(Boolean);
        for (const input of groupsForm.querySelectorAll("input[name=groupCodes]")) {
            input.checked = current.includes(input.value);
        }
        groupsBefore = current;
        groupsErrors.hidden = true;
        groupsDialog.showModal();
    });
}

groupsForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!groupsTargetId) {
        return;
    }
    const groupCodes = checkedGroups(groupsForm);
    groupsSubmit.disabled = true;
    try {
        await request(`${encodeURIComponent(groupsTargetId)}/groups`, { method: "PATCH", json: { groupCodes, groupCodesBefore: groupsBefore } });
        reloadWith(`회원 '${groupsUsername.textContent}'의 회원그룹을 변경했습니다.`);
    } catch (error) {
        showErrors(groupsErrors, error);
    } finally {
        groupsSubmit.disabled = false;
    }
});

for (const button of document.querySelectorAll(".toggle-status")) {
    button.addEventListener("click", async () => {
        if (button.disabled) {
            return;
        }
        const next = button.dataset.next;
        const label = next === "BLOCKED" ? "차단" : "차단 해제";
        if (!window.confirm(`회원 '${button.dataset.username}'을(를) ${label}할까요?`)) {
            return;
        }
        button.disabled = true;
        try {
            await request(`${encodeURIComponent(button.dataset.id)}/status`, { method: "PATCH", json: { status: next } });
            reloadWith(`회원 '${button.dataset.username}'을(를) ${label}했습니다.`);
        } catch (error) {
            button.disabled = false;
            window.alert(error.status ? error.message : window.adminApi.connectionError);
        }
    });
}

window.adminDialogs.confirmEach({
    buttons: ".delete-member",
    dialog: document.querySelector("#delete-dialog"),
    name: document.querySelector("#delete-username"),
    nameKey: "username",
    errors: document.querySelector("#delete-errors"),
    confirm: document.querySelector("#delete-confirm"),
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: username => `회원 '${username}'을(를) 삭제했습니다. 탈퇴 회원 메뉴에서 확인할 수 있습니다.`
});

// Picking a status or level shows the list at once; the search box waits for Enter or the button.
document.querySelectorAll("#member-filter select").forEach(select =>
    select.addEventListener("change", event => event.target.form.submit()));

document.querySelector("#open-bulk-level").addEventListener("click", () => {
    bulkErrors.hidden = true;
    bulkDialog.showModal();
});

bulkForm.addEventListener("submit", async event => {
    event.preventDefault();
    const from = Number(bulkForm.elements.from.value);
    const to = Number(bulkForm.elements.to.value);
    if (!window.confirm(`레벨 ${from} 이상인 회원을 모두 레벨 ${to}(으)로 바꿀까요?`)) {
        return;
    }
    bulkSubmit.disabled = true;
    try {
        const result = await request("levels", { method: "POST", json: { from, to } });
        reloadWith(`회원 ${result.changed}명의 레벨을 ${to}(으)로 바꿨습니다.`);
    } catch (error) {
        showErrors(bulkErrors, error);
    } finally {
        bulkSubmit.disabled = false;
    }
});
