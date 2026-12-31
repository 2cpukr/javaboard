"use strict";

// How to connect to Google Analytics (admin/google-analytics-setup.html): the property's ID is saved once Google has shown
// the property to the server, then the page opens again with its numbers; a refusal stands under the box.
const request = window.adminApi.client("../api/admin/google-analytics");
const form = document.querySelector("#property-form");

window.adminApi.saveForm(form, {
    errors: document.querySelector("#property-errors"),
    send: () => request("property", { method: "PUT", json: { propertyId: form.elements.propertyId.value } }),
    done: "구글 애널리틱스에 연결했습니다."
});
