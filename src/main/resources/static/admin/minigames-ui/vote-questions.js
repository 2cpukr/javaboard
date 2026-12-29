"use strict";

// The questions kept for A vs B (admin/minigame-vote-questions.html): adds, deletes and puts back at once, and takes this
// part of the screen anew from the server; what is typed in the settings stays. sort-rows.js puts them in order.
(() => {
    const request = window.adminApi.client("../api/admin/minigames/vote/questions");
    const page = window.adminApi.client(window.location.pathname);
    const labels = { choiceA: "A", choiceB: "B" };
    /** The lists whose 더 보기 was pressed. */
    const opened = new Set();
    const part = () => document.querySelector("#vote-questions");
    let busy = false;

    function open(more) {
        opened.add(more.dataset.more);
        more.previousElementSibling.querySelectorAll(":scope > li[hidden]").forEach(row => { row.hidden = false; });
        more.remove();
    }

    async function refresh() {
        const fresh = new DOMParser().parseFromString(await page("", { html: true }), "text/html").querySelector("#vote-questions");
        part().replaceChildren(...fresh.childNodes);
        part().querySelectorAll("[data-more]").forEach(more => opened.has(more.dataset.more) && open(more));
    }

    // Sends a change and shows the list as it is then; failed(error) tells what was refused.
    async function change(send, message, failed = window.adminNotice.failed) {
        if (busy) {
            return false;
        }
        busy = true;
        try {
            await send();
        } catch (error) {
            failed(error);
            return false;
        } finally {
            busy = false;
        }
        await refresh().then(() => window.adminNotice.show(message), () => window.adminNotice.reloadWith(message));
        return true;
    }

    document.addEventListener("submit", async event => {
        const form = event.target.closest("#vote-question-new");
        if (!form) {
            return;
        }
        event.preventDefault();
        const errors = document.querySelector("#vote-question-errors");
        errors.hidden = true;
        const question = Object.fromEntries(new FormData(form));
        if (await change(() => request("", { method: "POST", json: question }), "맨 위에 추가했습니다.",
            error => window.adminApi.showErrors(errors, error, labels))) {
            part().querySelector("[name=choiceA]")?.focus({ preventScroll: true });
        }
    });

    document.addEventListener("click", async event => {
        const button = event.target.closest("#vote-questions button");
        const row = button?.closest("li");
        if (button?.dataset.more) {
            const next = button.previousElementSibling.querySelector("li[hidden]");
            open(button);
            next.querySelector("button")?.focus({ preventScroll: true });
        } else if (button && "delete" in button.dataset) {
            const at = [...row.parentElement.children].indexOf(row);
            if (await window.askBox(button, `'${row.dataset.text}'을(를) 삭제할까요?`)
                && await change(() => request(row.dataset.id, { method: "DELETE" }), "질문을 삭제했습니다.")) {
                const left = part().querySelectorAll("[data-delete]");
                (left[at] ?? left[left.length - 1])?.focus({ preventScroll: true });
            }
        } else if (button && "again" in button.dataset) {
            await change(() => request(`${row.dataset.id}/again`, { method: "POST" }), "맨 뒤에 다시 넣었습니다.");
        }
    });
})();
