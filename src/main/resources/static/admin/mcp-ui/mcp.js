"use strict";

// The MCP screen: the board switches are saved together through PUT ../api/admin/mcp/boards (ids of the boards open to AI apps to read and to write on);
// a member's AI app connection is ended through DELETE ../api/admin/mcp/connections/{id}.
const request = window.adminApi.client("../api/admin/mcp");
const form = document.querySelector("#mcp-boards-form");

function picked(name) {
    return [...form.querySelectorAll(`input[name=${name}]:checked:enabled`)].map(box => Number(box.value));
}

// Writing needs reading: a board closed to reading cannot be opened for writing.
form.addEventListener("change", event => {
    if (event.target.name === "open") {
        event.target.closest("tr").querySelector("input[name=writable]").disabled = !event.target.checked;
    }
});

window.adminApi.saveForm(form, {
    errors: document.querySelector("#mcp-boards-errors"),
    labels: { open: "게시판", writable: "게시판" },
    send: () => request("boards", {
        method: "PUT",
        json: { open: picked("open"), writable: picked("writable") }
    }),
    done: saved => `AI 허용 게시판을 저장했습니다 (읽기 ${saved.filter(board => board.mcpOpen).length}개, 쓰기 ${saved.filter(board => board.mcpWritable).length}개).`
});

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
