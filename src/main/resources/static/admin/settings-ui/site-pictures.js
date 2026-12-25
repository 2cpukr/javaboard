"use strict";

// The site icon and the site's share picture (templates/admin/site-settings.html #site-icon, #share-picture): the
// setting's row shows the picture, and its 수정 (a link to the setting's page, the dialog's #id) opens the dialog.
// Choosing a file uploads it at once (the server redraws it) and reloads the page. There is no way back to the bundled
// picture: a new upload replaces the old one.
(() => {
    const request = window.adminApi.client("../api/admin/settings");

    function wire(id, key, rowClass, labels, done) {
        const dialog = document.querySelector(`#${id}`);
        const errors = document.querySelector(`#${id}-errors`);
        const file = document.querySelector(`#${id}-file`);
        const row = document.querySelector(`tr.setting-row[data-key='${key}']`);

        function open(event) {
            event?.preventDefault();
            errors.hidden = true;
            dialog.showModal();
        }

        if (row) {
            // The stored value is a file name; the row shows the picture instead.
            const picture = document.querySelector(`#${id}-preview`).cloneNode();
            picture.removeAttribute("id");
            picture.className = rowClass;
            row.querySelector(".setting-value").replaceChildren(picture);
            row.querySelector(".setting-page")?.addEventListener("click", open);
        }
        if (window.location.hash === `#${id}`) {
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
                await request(id, { method: "POST", body });
                window.adminNotice.reloadWith(done);
            } catch (error) {
                file.value = "";
                window.adminApi.showErrors(errors, error, labels);
            }
        });
    }

    wire("site-icon", "site.icon", "h-12 w-12 rounded-md border border-slate-200 object-contain", { file: "아이콘" },
        "사이트 아이콘을 바꿨습니다.");
    wire("share-picture", "site.share_picture", "h-12 rounded-md border border-slate-200", { file: "공유 그림" },
        "사이트 공유 그림을 바꿨습니다.");
})();
