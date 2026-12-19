"use strict";

// The site icon (templates/admin/site-settings.html #site-icon): the site.icon row shows the icon, and its 수정 (a link
// to the setting's page, #site-icon) opens the dialog. Choosing a file uploads it at once (the server redraws it as a
// 192px PNG) and reloads the page. There is no way back to the bundled icon: a new upload replaces the old one.
(() => {
    const request = window.adminApi.client("../api/admin/settings");
    const labels = { file: "아이콘" };
    const dialog = document.querySelector("#site-icon");
    const errors = document.querySelector("#site-icon-errors");
    const file = document.querySelector("#site-icon-file");
    const preview = document.querySelector("#site-icon-preview");
    const row = document.querySelector("tr.setting-row[data-key='site.icon']");

    function open(event) {
        event?.preventDefault();
        errors.hidden = true;
        dialog.showModal();
    }

    if (row) {
        // The stored value is a file name; the row shows the picture instead.
        const icon = preview.cloneNode();
        icon.removeAttribute("id");
        row.querySelector(".setting-value").replaceChildren(icon);
        row.querySelector(".setting-page")?.addEventListener("click", open);
    }
    if (window.location.hash === "#site-icon") {
        open();
    }

    file.addEventListener("change", async () => {
        const chosen = file.files[0];
        if (!chosen) {
            return;
        }
        const body = new FormData();
        body.append("file", chosen);
        try {
            await request("site-icon", { method: "POST", body });
            window.adminNotice.reloadWith("사이트 아이콘을 바꿨습니다.");
        } catch (error) {
            file.value = "";
            window.adminApi.showErrors(errors, error, labels);
        }
    });
})();
