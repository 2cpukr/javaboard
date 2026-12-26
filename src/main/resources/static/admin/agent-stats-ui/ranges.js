"use strict";

// "IP 펼치기" on User-Agent로 IP 보기: shows or hides the addresses of a range.
for (const toggle of document.querySelectorAll(".range-toggle")) {
    toggle.addEventListener("click", () => {
        const open = toggle.getAttribute("aria-expanded") !== "true";
        document.getElementById(toggle.getAttribute("aria-controls")).hidden = !open;
        toggle.setAttribute("aria-expanded", String(open));
        toggle.textContent = open ? "접기" : "IP 펼치기";
    });
}
