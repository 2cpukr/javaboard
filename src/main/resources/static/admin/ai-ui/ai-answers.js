"use strict";

// AI 답 보기: the boards that offer it (PUT boards), the day's limits and what each AI is told (PUT settings), a try of a search (POST try), and
// making every vector again (POST rebuild).
(() => {
    const request = window.adminApi.client("../api/admin/ai-answers");
    const make = (tag, className, text) => Object.assign(document.createElement(tag), { className, textContent: text ?? "" });

    const boards = document.querySelector("#boards-form");
    window.adminSettingForms.add(boards, {
        send: values => request("boards", { method: "PUT", json: { boards: values } }),
        done: "쓸 게시판을 저장했습니다. 글은 1분마다 조금씩 준비합니다."
    });

    for (const [id, done] of [["#limits-form", "하루 한도를 저장했습니다."], ["#prompts-form", "프롬프트를 저장했습니다."]]) {
        window.adminSettingForms.add(document.querySelector(id), {
            send: values => request("settings", { method: "PUT", json: values }), done
        });
    }

    window.adminDialogs.confirmEach({
        buttons: "#rebuild", dialog: document.querySelector("#rebuild-dialog"), nameKey: "id",
        errors: document.querySelector("#rebuild-errors"), confirm: document.querySelector("#rebuild-confirm"),
        action: () => request("rebuild", { method: "POST" }),
        doneMessage: () => "벡터를 지웠습니다. 1분마다 조금씩 다시 만듭니다."
    });

    const trying = document.querySelector("#try-form");
    const errors = trying.querySelector("[role=alert]");
    const button = trying.querySelector("button[type=submit]");
    const result = document.querySelector("#try-result");

    function foundRow({ number, title, address, how, nearness }) {
        const row = document.createElement("tr");
        const link = make("a", "font-medium text-indigo-700 hover:underline", title);
        link.href = new URL(`..${address}`, window.location.href).href;
        link.target = "_blank";
        link.rel = "noopener";
        const name = make("td", "px-2 py-2");
        name.append(link);
        row.append(make("td", "px-2 py-2 text-slate-500", number), name, make("td", "whitespace-nowrap px-2 py-2 text-slate-600", how),
            make("td", "whitespace-nowrap px-2 py-2 tabular-nums text-slate-600", nearness));
        return row;
    }

    function answerLine({ text, sources }) {
        const line = make("p", "", text);
        line.append(" ", make("span", "text-xs text-slate-500", sources.join(", ")));
        return line;
    }

    trying.addEventListener("submit", async event => {
        event.preventDefault();
        const label = button.textContent;
        button.disabled = true;
        button.textContent = "묻는 중...";
        errors.replaceChildren();
        errors.hidden = true;
        result.hidden = true;
        try {
            const { found, sentences, problem } = await request("try", {
                method: "POST", json: { boardId: Number(trying.elements.boardId.value), query: trying.elements.query.value }
            });
            result.querySelector("tbody").replaceChildren(...found.map(foundRow));
            document.querySelector("#try-found").hidden = !found.length;
            document.querySelector("#try-answer").replaceChildren(...(problem ? [make("p", "text-slate-500", problem)] : sentences.map(answerLine)));
            result.hidden = false;
        } catch (error) {
            window.adminApi.showErrors(errors, error, { query: "검색어", boardId: "게시판" });
        } finally {
            button.disabled = false;
            button.textContent = label;
        }
    });
})();
