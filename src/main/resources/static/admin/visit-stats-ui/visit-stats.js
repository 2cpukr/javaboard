"use strict";

// The visitor statistics page: the switch that shows today's and this month's visitors in the site sidebar.
const request = window.adminApi.client("../api/admin/visit-stats");
const form = document.querySelector("#sidebar-form");

window.adminApi.saveForm(form, {
    errors: document.querySelector("#sidebar-errors"),
    send: () => request("sidebar", { method: "PUT", json: { show: form.elements.show.checked } }),
    done: saved => saved.show ? "사이드바에 방문자 수를 보입니다." : "사이드바에서 방문자 수를 숨깁니다."
});
