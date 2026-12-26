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

/** After adding or appointing someone: the list again with their menu permissions open, as they have none yet. */
function reloadToPermissions(id, message) {
    history.replaceState(null, "", `#permissions-${id}`);
    reloadWith(message);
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
        const appointed = await request("appoint", {
            method: "POST",
            json: { nickname: fields.nickname.value, otpExempt: fields.otpExempt.checked }
        });
        reloadToPermissions(appointed.id, `회원 '${fields.nickname.value.trim()}'을(를) 관리자로 지정했습니다. 맡길 메뉴를 골라 저장하세요.`);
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
// groups; all of them or a group can be set at once, or as another administrator has them. Nothing applies until saved.
const permissionDialog = document.querySelector("#permission-dialog");
if (permissionDialog) {
    const permissionForm = document.querySelector("#permission-form");
    const permissionErrors = document.querySelector("#permission-errors");
    const permissionSubmit = document.querySelector("#permission-submit");
    const permissionHidden = document.querySelector("#permission-hidden");
    const copyRow = document.querySelector("#permission-copy-row");
    const copyFrom = document.querySelector("#permission-copy");
    const permissionButtons = [...document.querySelectorAll(".menu-permissions")];
    const choices = [...permissionForm.querySelectorAll(".menu-level")];
    let permissionTarget = null;

    const readLevels = id => request(`${encodeURIComponent(id)}/menu-permissions`);
    /** The menus a button for many sets: its group's, or all of them. */
    const choicesOf = button => [...(button.closest(".permission-group") ?? permissionForm).querySelectorAll(".menu-level")];

    function showPressed() {
        for (const button of permissionForm.querySelectorAll(".set-levels")) {
            const same = choicesOf(button).every(choice => choice.checked === (choice.value === button.dataset.level));
            button.setAttribute("aria-pressed", String(same));
        }
    }

    function showLevels(view) {
        const byKey = Object.fromEntries(view.menus.map(menu => [menu.key, menu.level]));
        for (const choice of choices) {
            choice.checked = choice.value === (byKey[choice.dataset.key] ?? "NONE");
        }
        showPressed();
    }

    function warnOfHidden(text) {
        permissionHidden.hidden = !text;
        permissionHidden.textContent = text;
    }

    // Rules the buttons do not show (DENY, other priorities) stay on save and win over a level that clashes.
    const ownHidden = () => permissionTarget.hiddenRules === 0 ? ""
        : `화면에 보이지 않는 규칙 ${permissionTarget.hiddenRules}개(거부 규칙, 다른 우선순위)는 저장해도 그대로 남고, 겹치는 선택보다 우선합니다.`;

    for (const button of permissionButtons) {
        button.addEventListener("click", async () => {
            try {
                const view = await readLevels(button.dataset.id);
                permissionTarget = { id: button.dataset.id, username: button.dataset.username, hiddenRules: view.hiddenRules };
                showLevels(view);
                document.querySelector("#permission-username").textContent = button.dataset.username;
                const others = permissionButtons.filter(other => other !== button);
                copyFrom.replaceChildren(copyFrom.options[0], ...others.map(other => new Option(other.dataset.username, other.dataset.id)));
                copyFrom.value = "";
                copyRow.hidden = others.length === 0;
                warnOfHidden(ownHidden());
                permissionErrors.hidden = true;
                permissionDialog.showModal();
            } catch (error) {
                window.alert(error.status ? error.message : window.adminApi.connectionError);
            }
        });
    }

    window.adminDialogs.fromAddress("permissions-", id => permissionButtons.find(button => button.dataset.id === id)?.click());

    copyFrom.addEventListener("change", async () => {
        const id = copyFrom.value;
        if (!id) {
            return;
        }
        const target = permissionTarget;
        permissionErrors.hidden = true;
        permissionSubmit.disabled = true;
        try {
            const view = await readLevels(id);
            // Closed, opened for someone else or another one chosen meanwhile.
            if (target !== permissionTarget || copyFrom.value !== id) {
                return;
            }
            showLevels(view);
            const left = view.hiddenRules === 0 ? ""
                : `고른 관리자에게 있는, 화면에 보이지 않는 규칙 ${view.hiddenRules}개(거부 규칙, 다른 우선순위)는 가져오지 않았습니다.`;
            warnOfHidden([ownHidden(), left].filter(Boolean).join(" "));
        } catch (error) {
            copyFrom.value = "";
            showErrors(permissionErrors, error);
        } finally {
            permissionSubmit.disabled = false;
        }
    });

    for (const button of permissionForm.querySelectorAll(".set-levels")) {
        button.addEventListener("click", () => {
            for (const choice of choicesOf(button)) {
                choice.checked = choice.value === button.dataset.level;
            }
            showPressed();
        });
    }
    permissionForm.addEventListener("change", showPressed);

    permissionForm.addEventListener("submit", async event => {
        event.preventDefault();
        permissionSubmit.disabled = true;
        try {
            await request(`${encodeURIComponent(permissionTarget.id)}/menu-permissions`, {
                method: "PUT",
                json: { menus: Object.fromEntries(choices.filter(choice => choice.checked).map(choice => [choice.dataset.key, choice.value])) }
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
