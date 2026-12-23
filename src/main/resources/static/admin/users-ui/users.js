"use strict";

const request = window.adminApi.client("../api/admin/users");
const createDialog = document.querySelector("#create-dialog");
const createForm = document.querySelector("#create-form");
const createErrors = document.querySelector("#create-errors");
const createSubmit = document.querySelector("#create-submit");
const editDialog = document.querySelector("#edit-dialog");
const editForm = document.querySelector("#edit-form");
const editErrors = document.querySelector("#edit-errors");
const editSubmit = document.querySelector("#edit-submit");
const fieldLabels = { username: "아이디", nickname: "닉네임", email: "이메일", password: "비밀번호" };
let editTargetId = null;

function showErrors(box, error) {
    window.adminApi.showErrors(box, error, fieldLabels);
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
            json: { username: fields.username.value, nickname: fields.nickname.value, email: fields.email.value,
                password: fields.password.value,
                otpExempt: fields.otpExempt.checked }
        });
    },
    done: () => `관리자 '${createForm.elements.username.value.trim().toLowerCase()}' 계정을 추가했습니다.`
});

for (const button of document.querySelectorAll(".edit-user")) {
    button.addEventListener("click", () => {
        if (button.disabled) {
            return;
        }
        editTargetId = button.dataset.id;
        editForm.reset();
        editForm.elements.username.value = button.dataset.username;
        // Empty when there is none yet or it is the username: a new one has to be chosen.
        editForm.elements.nickname.value = button.dataset.nickname ?? "";
        editForm.elements.email.value = button.dataset.email ?? "";
        // A super administrator always uses OTP when it is required, so the box is hidden for one.
        editForm.querySelector(".otp-exempt-box").hidden = button.dataset.protected === "true";
        editForm.elements.otpExempt.checked = button.dataset.otpExempt === "true";
        editErrors.hidden = true;
        editDialog.showModal();
        editForm.elements.nickname.focus();
    });
}

editForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!editTargetId) {
        return;
    }
    const fields = editForm.elements;
    if (fields.password.value !== fields.passwordConfirm.value) {
        showErrors(editErrors, { status: 400, message: "새 비밀번호와 확인 값이 일치하지 않습니다." });
        return;
    }
    editSubmit.disabled = true;
    try {
        await request(encodeURIComponent(editTargetId), {
            method: "PUT",
            json: { nickname: fields.nickname.value, email: fields.email.value, password: fields.password.value || null,
                otpExempt: editForm.querySelector(".otp-exempt-box").hidden ? null : fields.otpExempt.checked }
        });
        fields.password.value = "";
        fields.passwordConfirm.value = "";
        reloadWith(`관리자 '${fields.username.value}' 계정 정보를 수정했습니다.`);
    } catch (error) {
        showErrors(editErrors, error);
    } finally {
        editSubmit.disabled = false;
    }
});

window.adminDialogs.confirmEach({
    buttons: ".delete-user",
    dialog: document.querySelector("#delete-dialog"),
    name: document.querySelector("#delete-username"),
    nameKey: "username",
    errors: document.querySelector("#delete-errors"),
    confirm: document.querySelector("#delete-confirm"),
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: username => `관리자 '${username}' 계정을 삭제했습니다.`
});

const appointDialog = document.querySelector("#appoint-dialog");
const appointForm = document.querySelector("#appoint-form");
const appointErrors = document.querySelector("#appoint-errors");
const appointSubmit = document.querySelector("#appoint-submit");

document.querySelector("#open-appoint").addEventListener("click", () => {
    appointForm.reset();
    appointErrors.hidden = true;
    appointDialog.showModal();
});

appointForm.addEventListener("submit", async event => {
    event.preventDefault();
    const fields = appointForm.elements;
    appointSubmit.disabled = true;
    try {
        await request("appoint", {
            method: "POST",
            json: { username: fields.username.value, otpExempt: fields.otpExempt.checked }
        });
        reloadWith(`회원 '${fields.username.value.trim().toLowerCase()}'을(를) 관리자로 지정했습니다. "메뉴 권한"에서 맡길 메뉴를 주세요.`);
    } catch (error) {
        showErrors(appointErrors, error);
    } finally {
        appointSubmit.disabled = false;
    }
});

window.adminDialogs.confirmEach({
    buttons: ".dismiss-user",
    dialog: document.querySelector("#dismiss-dialog"),
    name: document.querySelector("#dismiss-username"),
    nameKey: "username",
    errors: document.querySelector("#dismiss-errors"),
    confirm: document.querySelector("#dismiss-confirm"),
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: username => `'${username}' 계정의 관리자를 해제했습니다. 회원으로는 그대로 활동합니다.`
});

window.adminDialogs.confirmEach({
    buttons: ".reset-otp",
    dialog: document.querySelector("#reset-otp-dialog"),
    name: document.querySelector("#reset-otp-username"),
    nameKey: "username",
    errors: document.querySelector("#reset-otp-errors"),
    confirm: document.querySelector("#reset-otp-confirm"),
    action: id => request(`${encodeURIComponent(id)}/otp`, { method: "DELETE" }),
    doneMessage: username => `관리자 '${username}' 계정의 2단계 인증을 초기화했습니다.`
});

// Menu permissions (super administrators): the dialog lists the menus granted per administrator in the sidebar's
// groups; each group can be set at once.
const permissionDialog = document.querySelector("#permission-dialog");
if (permissionDialog) {
    const permissionForm = document.querySelector("#permission-form");
    const permissionErrors = document.querySelector("#permission-errors");
    const permissionSubmit = document.querySelector("#permission-submit");
    const levels = [...permissionForm.querySelectorAll(".menu-level")];
    let permissionTarget = null;

    for (const button of document.querySelectorAll(".menu-permissions")) {
        button.addEventListener("click", async () => {
            try {
                const view = await request(`${encodeURIComponent(button.dataset.id)}/menu-permissions`);
                const byKey = Object.fromEntries(view.menus.map(menu => [menu.key, menu.level]));
                for (const select of levels) {
                    select.value = byKey[select.dataset.key] ?? "NONE";
                }
                permissionTarget = { id: button.dataset.id, username: button.dataset.username };
                document.querySelector("#permission-username").textContent = button.dataset.username;
                // Rules the selects do not show (DENY, other priorities) stay on save and win over a level that clashes.
                const hidden = document.querySelector("#permission-hidden");
                hidden.hidden = view.hiddenRules === 0;
                hidden.textContent = `화면에 보이지 않는 규칙 ${view.hiddenRules}개(거부 규칙, 다른 우선순위)는 저장해도 그대로 남고, 겹치는 선택보다 우선합니다.`;
                permissionErrors.hidden = true;
                permissionDialog.showModal();
            } catch (error) {
                window.alert(error.status ? error.message : window.adminApi.connectionError);
            }
        });
    }

    for (const button of permissionForm.querySelectorAll(".set-group")) {
        button.addEventListener("click", () => {
            for (const select of button.closest(".permission-group").querySelectorAll(".menu-level")) {
                select.value = button.dataset.level;
            }
        });
    }

    permissionForm.addEventListener("submit", async event => {
        event.preventDefault();
        permissionSubmit.disabled = true;
        try {
            await request(`${encodeURIComponent(permissionTarget.id)}/menu-permissions`, {
                method: "PUT",
                json: { menus: Object.fromEntries(levels.map(select => [select.dataset.key, select.value])) }
            });
            reloadWith(`관리자 '${permissionTarget.username}'의 메뉴 권한을 저장했습니다.`);
        } catch (error) {
            showErrors(permissionErrors, error);
        } finally {
            permissionSubmit.disabled = false;
        }
    });
}

// 역할·활성: the role and whether the account may use the admin area (not your own account, not appointed ones).
const standingDialog = document.querySelector("#standing-dialog");
if (standingDialog) {
    const standingName = document.querySelector("#standing-name");
    window.adminDialogs.editor({
        dialog: standingDialog,
        title: document.querySelector("#standing-title"),
        titles: { create: "역할·활성", edit: "역할·활성" },
        editButtons: ".edit-standing",
        errors: document.querySelector("#standing-errors"),
        submit: document.querySelector("#standing-submit"),
        labels: { role: "역할", active: "활성" },
        fill(fields, data) {
            standingName.textContent = data.username;
            fields.role.value = data.role;
            fields.active.checked = data.active === "true";
        },
        save: (id, fields) => request(`${encodeURIComponent(id)}/standing`, {
            method: "PUT",
            json: { role: fields.role.value, active: fields.active.checked }
        }),
        doneMessage: fields => `관리자 '${standingName.textContent}'의 역할·활성을 바꿨습니다.`
    });
}
