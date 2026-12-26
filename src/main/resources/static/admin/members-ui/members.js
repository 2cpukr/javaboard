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
    username: "아이디", nickname: "닉네임", email: "이메일", password: "비밀번호", groupCodes: "회원그룹",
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

window.adminApi.saveForm(createForm, {
    button: createSubmit,
    errors: createErrors,
    labels: fieldLabels,
    send: () => {
        const fields = createForm.elements;
        return request("", {
            method: "POST",
            json: {
                username: fields.username.value,
                nickname: fields.nickname.value,
                email: fields.email.value,
                password: fields.password.value,
                groupCodes: checkedGroups(createForm)
            }
        });
    },
    done: () => `회원 '${createForm.elements.username.value.trim().toLowerCase()}'을(를) 등록했습니다.`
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
        infoForm.elements.email.required = Boolean(info.email); // One that never had an email is saved without it.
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

// 풀기: a member kept out by wrong passwords may try again at once (a member blocked here has 차단 해제 instead).
for (const button of document.querySelectorAll(".unlock-sign-in")) {
    button.addEventListener("click", async () => {
        if (button.disabled) {
            return;
        }
        button.disabled = true;
        try {
            await request(`${encodeURIComponent(button.dataset.id)}/sign-in-lock`, { method: "DELETE" });
            reloadWith(`회원 '${button.dataset.username}'의 로그인 막힘을 풀었습니다. 바로 다시 로그인할 수 있습니다.`);
        } catch (error) {
            button.disabled = false;
            window.alert(error.status ? error.message : window.adminApi.connectionError);
        }
    });
}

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

window.adminDialogs.confirmEach({
    buttons: ".delete-member",
    dialog: document.querySelector("#delete-dialog"),
    opening: button => window.memberInfo.who(document.querySelector("#delete-who"), button.closest("tr")),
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
    bulkForm.reset(); // Both levels start empty: a level already picked could lower everyone by mistake.
    bulkErrors.hidden = true;
    bulkDialog.showModal();
});

bulkForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!bulkForm.elements.from.value || !bulkForm.elements.to.value) {
        showErrors(bulkErrors, { status: 400, message: "두 레벨을 모두 고르세요." });
        return;
    }
    const from = Number(bulkForm.elements.from.value);
    const to = Number(bulkForm.elements.to.value);
    bulkErrors.hidden = true;
    bulkSubmit.disabled = true;
    try {
        const { changed: members } = await request(`levels?from=${from}&to=${to}`);
        if (members === 0) {
            showErrors(bulkErrors, { status: 400, message: `레벨 ${to}(으)로 바꿀 회원이 없습니다.` });
            return;
        }
        bulkSubmit.disabled = false; // The question hangs on the button.
        if (!await window.askBox(bulkSubmit, `레벨 ${from} 이상인 회원 ${members.toLocaleString("ko-KR")}명(탈퇴 회원 포함)을 모두 레벨 ${to}(으)로 바꿀까요?`)) {
            return;
        }
        bulkSubmit.disabled = true;
        const result = await request("levels", { method: "POST", json: { from, to } });
        reloadWith(`회원 ${result.changed.toLocaleString("ko-KR")}명의 레벨을 ${to}(으)로 바꿨습니다.`);
    } catch (error) {
        showErrors(bulkErrors, error);
    } finally {
        bulkSubmit.disabled = false;
    }
});
