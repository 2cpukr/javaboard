"use strict";

// "개인정보 보기" on the log screens (admin/personal-info :: reveal): asks the server for the row's member and IP, which
// it writes to the audit log, and shows them in place of the masked ones. The server shows an IP that was opened whole for
// an hour, also in other rows, so those that may be the same one are asked for again.
const addressSelector = 'a[data-personal="ip"]';

async function openTheSame(masked) {
    if (![...document.querySelectorAll(addressSelector)].some(link => link.textContent.trim() === masked)) {
        return;
    }
    const response = await fetch(window.location.href, { headers: { Accept: "text/html" }, cache: "no-store" });
    if (!response.ok) {
        return;
    }
    const now = new DOMParser().parseFromString(await response.text(), "text/html");
    const addresses = new Map([...now.querySelectorAll(addressSelector)].map(link => [link.getAttribute("href"), link]));
    const stillMasked = new Set([...now.querySelectorAll(".reveal-personal")].map(button => button.dataset.personalUrl));
    for (const link of document.querySelectorAll(addressSelector)) {
        const same = addresses.get(link.getAttribute("href"));
        if (!same || link.textContent.trim() !== masked || same.textContent.trim() === masked) {
            continue;
        }
        link.textContent = same.textContent;
        const button = link.closest("[data-personal-row]")?.querySelector(".reveal-personal");
        if (button && !stillMasked.has(button.dataset.personalUrl)) {
            button.remove();
        }
    }
}

for (const button of document.querySelectorAll(".reveal-personal")) {
    const request = window.adminApi.client(button.dataset.personalUrl);
    button.addEventListener("click", async () => {
        button.disabled = true;
        const row = button.closest("[data-personal-row]");
        const masked = row.querySelector('[data-personal="ip"]')?.textContent.trim();
        try {
            const values = await request("", { method: "POST" });
            for (const place of row.querySelectorAll("[data-personal]")) {
                const value = values[place.dataset.personal];
                if (value) {
                    place.textContent = value;
                }
            }
            button.remove();
            if (values.ip && masked) {
                // Only a convenience: the next load shows them too.
                openTheSame(masked).catch(() => {});
            }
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
