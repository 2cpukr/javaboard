"use strict";

// "개인정보 보기" on the log screens (admin/personal-info :: reveal): asks the server for the row's member and IP, which
// it writes to the audit log, and shows them in place of the masked ones until the page is loaded again.
for (const button of document.querySelectorAll(".reveal-personal")) {
    const request = window.adminApi.client(button.dataset.personalUrl);
    button.addEventListener("click", async () => {
        button.disabled = true;
        try {
            const values = await request("", { method: "POST" });
            for (const place of button.closest("[data-personal-row]").querySelectorAll("[data-personal]")) {
                const value = values[place.dataset.personal];
                if (value) {
                    place.textContent = value;
                }
            }
            button.remove();
        } catch (error) {
            button.disabled = false;
            window.alert(error.status ? error.message : window.adminApi.connectionError);
        }
    });
}
