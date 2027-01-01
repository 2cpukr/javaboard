"use strict";

// The withdrawn members list: a member is restored (POST .../{id}/restore) or purged for good (POST .../{id}/purge); a
// purge, which cannot be undone, needs the member's whole username, which the list shows masked: the server compares it.
const request = window.adminApi.client("../api/admin/withdrawn-members");

window.adminDialogs.confirmEach({
    buttons: ".restore-member",
    dialog: document.querySelector("#restore-dialog"),
    name: document.querySelector("#restore-username"),
    nameKey: "username",
    errors: document.querySelector("#restore-errors"),
    confirm: document.querySelector("#restore-confirm"),
    action: id => request(`${encodeURIComponent(id)}/restore`, { method: "POST" }),
    doneMessage: username => `탈퇴 회원 '${username}'을(를) 복구했습니다. 회원 관리에서 볼 수 있습니다.`
});

window.adminDialogs.confirmEach({
    buttons: ".purge-member",
    dialog: document.querySelector("#purge-dialog"),
    name: document.querySelector("#purge-username"),
    nameKey: "username",
    errors: document.querySelector("#purge-errors"),
    confirm: document.querySelector("#purge-confirm"),
    typed: document.querySelector("#purge-typed"),
    action: (id, username) => request(`${encodeURIComponent(id)}/purge`, { method: "POST", json: { username } }),
    doneMessage: username => `탈퇴 회원 '${username}'을(를) 완전 삭제했습니다.`
});
