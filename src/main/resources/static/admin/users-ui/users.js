"use strict";

const request = window.adminApi.client("../api/admin/users");
const createDialog = document.querySelector("#create-dialog");
const createForm = document.querySelector("#create-form");
const createErrors = document.querySelector("#create-errors");
const createSubmit = document.querySelector("#create-submit");
const fieldLabels = { username: "아이디", nickname: "닉네임", email: "이메일", password: "비밀번호" };

function showErrors(box, error) {
    window.adminApi.showErrors(box, error, fieldLabels);
}

document.querySelector("#open-create").addEventListener("click", () => {
    createForm.reset();
    createErrors.hidden = true;
    window.adminDialogs.open(createDialog);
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

const otpExemptBox = document.querySelector("#edit-form .otp-exempt-box");
window.adminDialogs.editor({
    dialog: document.querySelector("#edit-dialog"),
    title: document.querySelector("#edit-title"),
    titles: { edit: "관리자 정보 수정" },
    editButtons: ".edit-user",
    errors: document.querySelector("#edit-errors"),
    submit: document.querySelector("#edit-submit"),
    labels: fieldLabels,
    fill(fields, data) {
        fields.username.value = data.username;
        // Empty when there is none yet or it is the username: a new one has to be chosen.
        fields.nickname.value = data.nickname ?? "";
        fields.email.value = data.email ?? "";
        fields.email.required = Boolean(data.email);
        // A super administrator always uses OTP when it is required, so the box is hidden for one.
        otpExemptBox.hidden = data.protected === "true";
        fields.otpExempt.checked = data.otpExempt === "true";
    },
    save(id, fields) {
        if (fields.password.value !== fields.passwordConfirm.value) {
            const message = "새 비밀번호와 확인 값이 일치하지 않습니다.";
            throw Object.assign(new Error(message), { status: 400, fields: { passwordConfirm: message } });
        }
        return request(encodeURIComponent(id), {
            method: "PUT",
            json: { nickname: fields.nickname.value, email: fields.email.value, password: fields.password.value || null,
                otpExempt: otpExemptBox.hidden ? null : fields.otpExempt.checked }
        });
    },
    doneMessage: fields => `관리자 '${fields.username.value}' 계정 정보를 수정했습니다.`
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
    window.adminDialogs.open(appointDialog);
});

appointForm.addEventListener("submit", async event => {
    event.preventDefault();
    const fields = appointForm.elements;
    appointSubmit.disabled = true;
    try {
        const appointed = await request("appoint", {
            method: "POST",
            json: { nickname: fields.nickname.value, otpExempt: fields.otpExempt.checked }
        });
        // They have no menu permissions yet: on to 메뉴 관리 with theirs.
        window.adminDialogs.finish(appointDialog, `회원 '${fields.nickname.value.trim()}'을(를) 관리자로 지정했습니다. 맡길 메뉴를 골라 저장하세요.`,
            `menus#admin-${appointed.id}`);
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

// 역할·사용: the role and whether the account may use the admin area (not your own account, not appointed ones).
const standingDialog = document.querySelector("#standing-dialog");
if (standingDialog) {
    const standingName = document.querySelector("#standing-name");
    window.adminDialogs.editor({
        dialog: standingDialog,
        title: document.querySelector("#standing-title"),
        titles: { edit: "역할·사용" },
        editButtons: ".edit-standing",
        errors: document.querySelector("#standing-errors"),
        submit: document.querySelector("#standing-submit"),
        labels: { role: "역할", active: "계정 사용" },
        fill(fields, data) {
            standingName.textContent = data.username;
            fields.role.value = data.role;
            fields.active.checked = data.active === "true";
        },
        save: (id, fields) => request(`${encodeURIComponent(id)}/standing`, {
            method: "PUT",
            json: { role: fields.role.value, active: fields.active.checked }
        }),
        doneMessage: fields => `관리자 '${standingName.textContent}'의 역할·사용을 바꿨습니다.`
    });
}
