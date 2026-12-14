"use strict";

// The withdrawal dialog on the member's page. The server sets data-open="true" when the withdrawal failed
// (e.g. a wrong password), so the dialog opens again with the error.
const withdrawDialog = document.querySelector("#withdraw-dialog");

document.querySelector("#open-withdraw").addEventListener("click", () => {
    withdrawDialog.showModal();
    withdrawDialog.querySelector("input[type=password]")?.focus();
});

for (const button of withdrawDialog.querySelectorAll("[data-close]")) {
    button.addEventListener("click", () => withdrawDialog.close());
}

if (withdrawDialog.dataset.open === "true") {
    withdrawDialog.showModal();
}
