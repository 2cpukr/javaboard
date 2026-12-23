"use strict";

// The word filter page: all lists are saved together through PUT ../api/admin/word-filter; the boxes then show the
// lists as stored (trimmed, repeats merged) and the counters how many words each has.
const request = window.adminApi.client("../api/admin/word-filter");
const form = document.querySelector("#word-filter-form");
const errors = document.querySelector("#word-filter-errors");
const save = form.querySelector("button[type=submit]");
const boxes = [...form.querySelectorAll("textarea")];

function counter(box) {
    return form.querySelector(`.word-count[data-for="${box.name}"]`);
}

function wordCount(text) {
    return new Set(text.split(/[\r\n,]+/).map(word => word.trim()).filter(Boolean)).size;
}

for (const box of boxes) {
    box.addEventListener("input", () => {
        counter(box).textContent = wordCount(box.value);
    });
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    save.disabled = true;
    errors.replaceChildren();
    errors.hidden = true;
    try {
        const lists = Object.fromEntries(boxes.map(box => [box.name, box.value]));
        const saved = await request("", { method: "PUT", json: { lists } });
        for (const list of saved) {
            const box = form.elements[list.id];
            box.value = list.words;
            counter(box).textContent = list.count;
        }
        window.adminNotice.show("금지어를 저장했습니다.");
    } catch (error) {
        window.adminApi.showErrors(errors, error, Object.fromEntries(boxes.map(box => [box.name, box.dataset.label])));
    } finally {
        save.disabled = false;
    }
});

// The search of everything saved for the typed words (post titles and texts, comments, nicknames, greetings): POST
// ../api/admin/word-filter/scan starts it on the
// server with the ticked kinds, then GET tells how it stands every second until it is done. The last result is shown
// again when the page is opened. Every value is set as text (posts are members' writing).
const scanForm = document.querySelector("#word-scan-form");
const scanErrors = document.querySelector("#word-scan-errors");
const scanButton = scanForm.querySelector("button[type=submit]");
const scanResult = document.querySelector("#word-scan-result");
const scanSummary = document.querySelector("#word-scan-summary");
const scanRows = document.querySelector("#word-scan-rows");
const scanTable = document.querySelector("#word-scan-table");
const numbers = new Intl.NumberFormat("ko-KR");
const POLL_MILLIS = 1000;

function element(tag, className, text) {
    const node = document.createElement(tag);
    if (className) {
        node.className = className;
    }
    if (text) {
        node.textContent = text;
    }
    return node;
}

function scanRow(hit) {
    const row = element("tr", "align-top hover:bg-slate-50/60");
    row.append(element("td", "whitespace-nowrap px-4 py-3 text-slate-700", hit.kind));
    row.append(element("td", "whitespace-nowrap px-4 py-3 text-slate-700", hit.place));
    const content = element("td", "min-w-[16rem] max-w-md px-4 py-3");
    const link = element("a", "font-medium text-indigo-600 hover:underline break-all", hit.title);
    link.href = ".." + hit.link;
    link.target = "_blank";
    link.rel = "noopener";
    const excerpt = element("p", "mt-1 break-all text-xs text-slate-500", hit.before);
    if (hit.found) {
        excerpt.append(element("mark", "rounded bg-yellow-100 px-1 text-slate-900", hit.found));
    }
    excerpt.append(hit.after);
    content.append(link, excerpt);
    row.append(content);
    const word = element("td", "whitespace-nowrap px-4 py-3");
    word.append(element("span", "rounded bg-red-50 px-1.5 py-0.5 text-xs font-medium text-red-700", hit.word));
    row.append(word);
    row.append(element("td", "whitespace-nowrap px-4 py-3 tabular-nums text-slate-500", hit.date));
    return row;
}

function summary(result) {
    const looked = result.looked.map(item => `${item.label} ${numbers.format(item.count)}개`).join("·");
    const found = numbers.format(result.hits.length);
    if (result.running) {
        return `찾는 중입니다… ${looked}를 살펴 ${found}건을 찾았습니다.`;
    }
    const when = `(${result.startedAt}에 시작한 찾기, "${result.words}") `;
    if (result.failure) {
        return when + result.failure;
    }
    return when + (result.hits.length
        ? `${looked}를 모두 살펴 ${found}건을 찾았습니다.` + (result.full ? " 결과가 많아 여기까지만 보입니다." : "")
        : `${looked}를 모두 살펴보았고, 그 단어가 들어간 것은 없습니다.`);
}

function show(result) {
    scanButton.disabled = result.running;
    scanButton.textContent = result.running ? "찾는 중…" : "찾기";
    if (!result.startedAt) {
        return;
    }
    scanSummary.textContent = summary(result);
    scanRows.replaceChildren(...result.hits.map(scanRow));
    scanTable.hidden = result.hits.length === 0;
    scanResult.hidden = false;
    if (result.running) {
        setTimeout(follow, POLL_MILLIS);
    }
}

async function follow() {
    try {
        show(await request("scan"));
    } catch (error) {
        scanButton.disabled = false;
        scanButton.textContent = "찾기";
        window.adminApi.showErrors(scanErrors, error);
    }
}

scanForm.addEventListener("submit", async event => {
    event.preventDefault();
    scanErrors.replaceChildren();
    scanErrors.hidden = true;
    scanButton.disabled = true;
    try {
        const form = new FormData(scanForm);
        show(await request("scan", { method: "POST", json: { words: form.get("words"), kinds: form.getAll("kinds") } }));
    } catch (error) {
        scanButton.disabled = false;
        window.adminApi.showErrors(scanErrors, error, { words: "찾을 단어", kinds: "찾을 곳" });
        if (error.status === 409) {
            follow();
        }
    }
});

follow();
