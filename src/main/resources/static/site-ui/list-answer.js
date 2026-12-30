"use strict";

// "AI 답 보기" over a searched list (board/list-answer.html): asks the site, which has an AI read the posts found, and puts
// the answer in the button's place. All of it is put in as text: members wrote what the AI read.
(() => {
    const FAILED = "지금은 답을 만들지 못했습니다. 잠시 뒤 다시 눌러 주세요.";
    const make = (tag, className, text) => Object.assign(document.createElement(tag), { className, textContent: text });

    async function answerOf(form) {
        try {
            const response = await fetch(form.action, { method: "POST", body: new URLSearchParams(new FormData(form)), headers: { Accept: "application/json" } });
            return response.ok ? await response.json() : { problem: FAILED };
        } catch {
            return { problem: FAILED };
        }
    }

    function sentence({ text, sources }) {
        const line = make("p", "", text);
        const numbers = make("span", "list-answer-number", sources.join(", "));
        numbers.setAttribute("aria-label", `근거 글 ${sources.join(", ")}`);
        line.append(" ", numbers);
        return line;
    }

    function source({ number, title, author, address }) {
        const item = document.createElement("li");
        const link = make("a", "", title);
        link.href = address;
        item.append(make("span", "list-answer-number", number), link, make("span", "list-answer-author", author));
        return item;
    }

    for (const form of document.querySelectorAll(".list-answer")) {
        const part = name => form.querySelector(`[data-answer${name}]`);
        const button = form.querySelector(".list-answer-button");
        form.addEventListener("submit", async event => {
            event.preventDefault();
            if (button.getAttribute("aria-busy") === "true") {
                return;
            }
            button.setAttribute("aria-busy", "true");
            // One already made comes at once: the words would only flash.
            const slow = setTimeout(() => { part("-wait").textContent = "찾은 글을 읽고 있습니다…"; }, 300);
            const answer = await answerOf(form);
            clearTimeout(slow);
            button.removeAttribute("aria-busy");
            if (answer.left !== undefined) {
                form.querySelectorAll("[data-answer-left]").forEach(left => { left.textContent = answer.left; });
            }
            if (!answer.sentences?.length) {
                part("-wait").textContent = answer.problem ?? FAILED;
                return;
            }
            part("-wait").textContent = "";
            part("-text").replaceChildren(...answer.sentences.map(sentence));
            part("-scope").textContent = answer.scope;
            part("-sources").replaceChildren(...answer.sources.map(source));
            part("-ask").hidden = true;
            part("").hidden = false;
            part("").querySelector("h2").focus();
        });
    }
})();
