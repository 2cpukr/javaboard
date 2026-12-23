"use strict";

// "차단" on a row of a record of IP addresses (admin/block-address.html): the server blocks the address of that row, which
// the page only knows masked.
for (const menu of new Set([...document.querySelectorAll(".block-address")].map(button => button.dataset.menu))) {
    const request = window.adminApi.client("../api/admin/ip-blocks/recorded");
    window.adminDialogs.confirmEach({
        buttons: `.block-address[data-menu="${menu}"]`,
        dialog: document.querySelector("#block-dialog"),
        name: document.querySelector("#block-name"),
        nameKey: "name",
        errors: document.querySelector("#block-errors"),
        confirm: document.querySelector("#block-confirm"),
        action: id => request("", { method: "POST", json: { menu, id: Number(id) } }),
        doneMessage: address => `${address}을 차단했습니다.`
    });
}
