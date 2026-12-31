"use strict";

// "AI 요약" on what a link leads to (dto/board/LinkBox): opens the summary under its title. For a page in another language more
// about it follows, asked for (data-from) when first opened: the very first reader waits while an AI writes it, everyone after
// them does not. When there is no more to be had the summary stands alone.
(() => {
    const from = document.currentScript.dataset.from;

    async function linesFor(address) {
        try {
            const response = await fetch(`${from}?${new URLSearchParams({ address })}`, { headers: { Accept: "application/json" } });
            return response.ok ? (await response.json()).lines ?? [] : [];
        } catch {
            return [];
        }
    }

    for (const button of document.querySelectorAll(".link-box-ai")) {
        const summary = button.closest(".link-box-about").querySelector(".link-box-text");
        // Nothing more to ask for: a page in Korean, or what was asked for is here or on its way.
        let asked = !button.dataset.moreOf;

        async function more() {
            asked = true;
            const detail = document.createElement("span");
            detail.className = "link-box-detail";
            detail.setAttribute("aria-live", "polite");
            summary.insertBefore(detail, summary.querySelector(".link-box-off"));
            // One already made comes at once: the words would only flash.
            const slow = setTimeout(() => { detail.textContent = "원문을 읽고 정리하는 중..."; }, 300);
            const lines = await linesFor(button.dataset.moreOf);
            clearTimeout(slow);
            if (!lines.length) {
                detail.remove();
                asked = false;
                return;
            }
            const list = document.createElement("ul");
            list.append(...lines.map(line => Object.assign(document.createElement("li"), { textContent: line })));
            detail.replaceChildren(list);
        }

        button.addEventListener("click", () => {
            summary.hidden = !summary.hidden;
            button.setAttribute("aria-expanded", String(!summary.hidden));
            if (!summary.hidden && !asked) {
                more();
            }
        });
    }
})();
