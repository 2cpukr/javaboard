"use strict";

// "한국어로 자세히 보기" under the summary of a link to a page in another language (dto/board/LinkBox): opens what an AI wrote about it at
// length, asked for (data-from) when first pressed. The very first reader waits while it is made; everyone after them does not.
(() => {
    const from = document.currentScript.dataset.from;
    const FAILED = "지금은 정리하지 못했습니다. 나중에 다시 눌러 주세요.";

    function open(button, detail, shown) {
        detail.hidden = !shown;
        button.setAttribute("aria-expanded", String(shown));
        button.textContent = shown ? "접기" : button.dataset.closed;
    }

    async function answerFor(address) {
        try {
            const response = await fetch(`${from}?${new URLSearchParams({ address })}`, { headers: { Accept: "application/json" } });
            return response.ok ? await response.json() : { problem: FAILED };
        } catch {
            return { problem: FAILED };
        }
    }

    for (const button of document.querySelectorAll(".link-box-more")) {
        const detail = document.createElement("span");
        detail.className = "link-box-detail";
        detail.setAttribute("aria-live", "polite");
        button.dataset.closed = button.textContent;
        let made = false;
        button.addEventListener("click", async () => {
            if (made) {
                open(button, detail, detail.hidden);
                return;
            }
            if (button.getAttribute("aria-busy") === "true") {
                return;
            }
            button.setAttribute("aria-busy", "true");
            button.after(detail);
            // One already made comes at once: the words would only flash.
            const slow = setTimeout(() => { detail.textContent = "원문을 읽고 정리하는 중..."; }, 300);
            const answer = await answerFor(button.dataset.address);
            clearTimeout(slow);
            button.removeAttribute("aria-busy");
            if (!answer.lines?.length) {
                detail.textContent = answer.problem ?? FAILED;
                return;
            }
            made = true;
            const list = document.createElement("ul");
            list.append(...answer.lines.map(line => Object.assign(document.createElement("li"), { textContent: line })));
            detail.replaceChildren(list);
            open(button, detail, true);
        });
    }
})();
