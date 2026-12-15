"use strict";

// The MCP screen: the board switches are saved together through PUT ../api/admin/mcp/boards (ids of the open boards);
// a member's AI app connection is ended through DELETE ../api/admin/mcp/connections/{id}.
const request = window.adminApi.client("../api/admin/mcp");
const form = document.querySelector("#mcp-boards-form");
const errors = document.querySelector("#mcp-boards-errors");
const save = form.querySelector("button[type=submit]");

form.addEventListener("submit", async event => {
    event.preventDefault();
    save.disabled = true;
    errors.replaceChildren();
    errors.hidden = true;
    try {
        const open = [...form.querySelectorAll("input[name=open]:checked")].map(box => Number(box.value));
        const saved = await request("boards", { method: "PUT", json: { open } });
        for (const board of saved) {
            const box = form.querySelector(`#mcp-board-${board.id}`);
            if (box) {
                box.checked = board.mcpOpen;
            }
        }
        window.adminNotice.show(`AI 허용 게시판을 저장했습니다 (${open.length}개 허용).`);
    } catch (error) {
        window.adminApi.showErrors(errors, error, { open: "게시판" });
    } finally {
        save.disabled = false;
    }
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
