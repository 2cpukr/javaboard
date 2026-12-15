"use strict";

// The site icon card of the site settings page (templates/admin/site-settings.html): choosing a file uploads it at
// once (the server redraws it as a 192px PNG); "기본 아이콘으로" goes back to the bundled icon. Both reload the page,
// whose settings table then shows the new site.icon value.
(() => {
    const request = window.adminApi.client("../api/admin/settings");
    const labels = { file: "아이콘" };
    const errors = document.querySelector("#site-icon-errors");
    const file = document.querySelector("#site-icon-file");
    const remove = document.querySelector("#site-icon-remove");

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

    remove.addEventListener("click", async () => {
        remove.disabled = true;
        try {
            await request("site-icon", { method: "DELETE" });
            window.adminNotice.reloadWith("기본 아이콘으로 되돌렸습니다.");
        } catch (error) {
            window.adminApi.showErrors(errors, error, labels);
        } finally {
            remove.disabled = false;
        }
    });
})();
