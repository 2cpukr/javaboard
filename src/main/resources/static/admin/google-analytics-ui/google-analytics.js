"use strict";

// Connecting to Google Analytics (admin/google-analytics-setup.html) and the connection's line under the numbers
// (admin/google-analytics.html). "구글 계정으로 연결" goes on to Google's own page, which comes back to the screen. The
// property picked from the account's list is saved once Google has shown it to the server, then the page opens again with
// its numbers; a refusal stands under the list.
const request = window.adminApi.client("../api/admin/google-analytics");
const form = document.querySelector("#property-form");
const connect = document.querySelector("#connect");

if (form) {
    window.adminApi.saveForm(form, {
        errors: document.querySelector("#property-errors"),
        send: async () => {
            await request("property", { method: "PUT", json: { propertyId: form.elements.propertyId.value } });
            history.replaceState(null, "", location.pathname); // Not the list again (?choose=true).
        },
        done: "구글 애널리틱스에 연결했습니다."
    });
}

connect?.addEventListener("click", async () => {
    connect.disabled = true;
    try {
        window.location.assign((await request("connection", { method: "POST" })).url);
    } catch (error) {
        connect.disabled = false;
        window.adminNotice.failed(error);
    }
});
// Coming back with the browser's back button shows the page as it was left.
window.addEventListener("pageshow", () => { if (connect) { connect.disabled = false; } });

for (const button of document.querySelectorAll(".disconnect")) {
    button.addEventListener("click", async () => {
        if (!await window.askBox(button, "구글 계정과 연결을 끊을까요? 구글에 쌓인 숫자는 그대로 있습니다.")) {
            return;
        }
        button.disabled = true;
        try {
            const { told } = await request("connection", { method: "DELETE" });
            window.adminNotice.goWith(location.pathname, told ? "연결을 끊었습니다."
                : "이 사이트에서는 끊었지만 구글에 알리지 못했습니다. 구글 계정의 '서드 파티 앱 및 서비스'에서도 지워 주세요.");
        } catch (error) {
            button.disabled = false;
            window.adminNotice.failed(error);
        }
    });
}
