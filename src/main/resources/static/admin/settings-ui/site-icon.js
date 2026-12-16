"use strict";

// The site icon card of the site settings page (templates/admin/site-settings.html): choosing a file uploads it at
// once (the server redraws it as a 192px PNG) and reloads the page, whose settings table then shows the new site.icon
// value. There is no way back to the bundled icon: a new upload replaces the old one.
(() => {
    const request = window.adminApi.client("../api/admin/settings");
    const labels = { file: "아이콘" };
    const errors = document.querySelector("#site-icon-errors");
    const file = document.querySelector("#site-icon-file");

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
