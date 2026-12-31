"use strict";

// The MCP screen: its settings are saved through PUT ../api/admin/mcp/settings and the board switches are saved together through PUT ../api/admin/mcp/boards (ids of the boards open to AI apps to read and to write on);
// a member's AI app connection is ended through DELETE ../api/admin/mcp/connections/{id}.
const request = window.adminApi.client("../api/admin/mcp");
const form = document.querySelector("#mcp-boards-form");

function picked(name) {
    return [...form.querySelectorAll(`input[name=${name}]:checked:enabled`)].map(box => Number(box.value));
}

// Writing needs reading: a board closed to reading cannot be opened for writing.
const lockWriting = () => form.querySelectorAll("input[name=open]").forEach(open => {
    open.closest("tr").querySelector("input[name=writable]").disabled = !open.checked;
});
form.addEventListener("change", lockWriting);
form.addEventListener("reset", () => setTimeout(lockWriting));

window.adminSettingForms.add(form, {
    send: () => request("boards", { method: "PUT", json: { open: picked("open"), writable: picked("writable") } }),
    done: "AI를 허용할 게시판을 저장했습니다."
});

// Only super administrators are given the settings.
const settings = document.querySelector("#mcp-settings");
if (settings) {
    window.adminSettingForms.add(settings, {
        send: values => request("settings", { method: "PUT", json: values }),
        done: "AI 연결 설정을 저장했습니다."
    });
}

window.adminDialogs.confirmEach({
    buttons: ".mcp-connection-end",
    dialog: document.querySelector("#mcp-end-dialog"),
    name: document.querySelector("#mcp-end-name"),
    nameKey: "name",
    errors: document.querySelector("#mcp-end-errors"),
    confirm: document.querySelector("#mcp-end-confirm"),
    action: id => request(`connections/${encodeURIComponent(id)}`, { method: "DELETE" }),
    doneMessage: name => `${name} 연결을 끊었습니다.`
});
