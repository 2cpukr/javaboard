"use strict";

// Copying text for the site pages: window.javaboardCopy(text) copies it (a promise; it fails when the browser will not).
// Buttons with data-copy="<text>" copy that text and show the outcome in the element named by data-copy-status.
(() => {
    async function copy(text) {
        if (navigator.clipboard && window.isSecureContext) {
            await navigator.clipboard.writeText(text);
            return;
        }
        // Without the clipboard API (plain http): select the text in a field the user can copy from.
        const field = document.createElement("textarea");
        field.value = text;
        field.setAttribute("readonly", "");
        field.className = "sr-only";
        document.body.append(field);
        field.select();
        const copied = document.execCommand("copy");
        field.remove();
        if (!copied) {
            throw new Error("copy failed");
        }
    }

    window.javaboardCopy = copy;

    function start() {
        for (const button of document.querySelectorAll("button[data-copy]")) {
            button.addEventListener("click", async () => {
                const status = document.getElementById(button.dataset.copyStatus);
                try {
                    await copy(button.dataset.copy);
                    if (status) {
                        status.textContent = "복사했습니다.";
                    }
                } catch (error) {
                    if (status) {
                        status.textContent = "복사하지 못했습니다. 주소를 직접 선택해 복사해 주세요.";
                    }
                }
            });
        }
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", start);
    } else {
        start();
    }
})();
