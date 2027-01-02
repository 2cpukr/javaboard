"use strict";

// "개인정보 보기" on the log screens (admin/personal-info :: reveal): asks the server for the row's member and IP, which
// it writes to the audit log, and shows them in place of the masked ones. The server shows a member and an IP that were
// opened whole for an hour, also in other rows, so when other rows may hold the same ones the page is asked for again and
// only what it now shows whole is taken over.
const shownOf = place => `${place.dataset.personal}:${place.textContent.trim()}`;

const maskedRows = () => [...document.querySelectorAll("[data-personal-row]")]
    .filter(row => row.dataset.personalRow && row.querySelector(".reveal-personal"));

async function openTheSame(masked) {
    if (!maskedRows().some(row => [...row.querySelectorAll("[data-personal]")].some(place => masked.has(shownOf(place))))) {
        return;
    }
    const response = await fetch(window.location.href, { headers: { Accept: "text/html" }, cache: "no-store" });
    if (!response.ok) {
        return;
    }
    const now = new DOMParser().parseFromString(await response.text(), "text/html");
    const freshRows = new Map([...now.querySelectorAll("[data-personal-row]")].map(row => [row.dataset.personalRow, row]));
    for (const row of maskedRows()) {
        const fresh = freshRows.get(row.dataset.personalRow);
        if (!fresh) {
            continue;
        }
        const places = fresh.querySelectorAll("[data-personal]");
        row.querySelectorAll("[data-personal]").forEach((place, at) => {
            if (places[at]?.dataset.personal === place.dataset.personal) {
                place.textContent = places[at].textContent;
            }
        });
        if (!fresh.querySelector(".reveal-personal")) {
            row.querySelector(".reveal-personal").remove();
        }
    }
}

for (const button of document.querySelectorAll(".reveal-personal")) {
    const request = window.adminApi.client(button.dataset.personalUrl);
    button.addEventListener("click", async () => {
        button.disabled = true;
        const row = button.closest("[data-personal-row]");
        const masked = new Set();
        try {
            const values = await request("", { method: "POST" });
            for (const place of row.querySelectorAll("[data-personal]")) {
                const value = values[place.dataset.personal];
                if (value) {
                    masked.add(shownOf(place));
                    place.textContent = value;
                }
            }
            button.remove();
            // Only a convenience: the next load shows them too.
            openTheSame(masked).catch(() => {});
        } catch (error) {
            button.disabled = false;
            window.adminNotice.failed(error);
        }
    });
}

// "AbuseIPDB" (admin/personal-info :: check) appears once its row's address is shown whole, however it was opened.
for (const check of document.querySelectorAll(".address-check[hidden]")) {
    const address = check.closest("[data-personal-row]")?.querySelector('[data-personal="ip"]');
    if (!address) {
        continue;
    }
    new MutationObserver((changes, watching) => {
        const ip = address.textContent.trim();
        if (ip && !ip.includes("*")) {
            const link = check.querySelector("a");
            link.href = link.dataset.addressCheck + encodeURIComponent(ip);
            check.hidden = false;
            watching.disconnect();
        }
    }).observe(address, { childList: true, characterData: true, subtree: true });
}
