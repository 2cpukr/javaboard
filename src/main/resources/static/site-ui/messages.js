"use strict";

// The message window's pages (templates/messages/).

// A box: the checkbox of the head row checks every row, and shows whether all or some of them are checked.
const selectAll = document.querySelector("#select-all");
if (selectAll) {
    const rows = [...document.querySelectorAll(".message-check")];
    const showChecked = () => {
        const checked = rows.filter(box => box.checked).length;
        selectAll.checked = checked > 0 && checked === rows.length;
        selectAll.indeterminate = checked > 0 && checked < rows.length;
    };
    selectAll.addEventListener("change", () => {
        for (const box of rows) {
            box.checked = selectAll.checked;
        }
    });
    for (const box of rows) {
        box.addEventListener("change", showChecked);
    }
    // Coming back to the page, the browser may have kept the checks.
    window.addEventListener("pageshow", showChecked);
}

// The search is folded behind the magnifier of the head row and opens in its place: half of the row, or the whole row on a phone (site.css)
// (fragments/search-fold.html). Escape or its ✕ closes it.
const searchOpen = document.querySelector(".search-open");
if (searchOpen) {
    const fold = document.querySelector("#search-fold");
    const words = fold.querySelector("input[type=search]");
    const showSearch = open => {
        fold.hidden = !open;
        searchOpen.hidden = open;
        searchOpen.setAttribute("aria-expanded", String(open));
        if (open) {
            words.focus();
            words.select();
        } else {
            searchOpen.focus();
        }
    };
    searchOpen.addEventListener("click", () => showSearch(true));
    fold.querySelector(".search-close").addEventListener("click", () => showSearch(false));
    fold.addEventListener("keydown", event => {
        if (event.key === "Escape") {
            event.preventDefault();
            showSearch(false);
        }
    });
}

// The message form: receivers are added one exact nickname at a time. Each is checked with the server first and
// shown as a removable name; the form sends them as hidden "recipients" fields. Without this script the text box
// itself is sent as one receiver.
const picker = document.querySelector("#recipient-picker");
if (picker) {
    const input = picker.querySelector("#recipient-input");
    const add = picker.querySelector("#recipient-add");
    const list = picker.querySelector("#recipient-list");
    const status = picker.querySelector("#recipient-status");
    const max = Number(picker.dataset.max);
    const checkUrl = picker.dataset.checkUrl;

    const chosen = () => [...list.querySelectorAll("input[name=recipients]")].map(field => field.value);

    // Something to do differently shows; "added" is only read out, as the name itself appears.
    function show(message, error) {
        status.textContent = message;
        status.classList.toggle("sr-only", !error);
        status.classList.toggle("text-rose-700", error);
        status.classList.toggle("text-slate-500", !error);
    }

    // Members lately written to: one tap adds them. Those already chosen are left out of the row.
    const recent = picker.querySelector("#recipient-recent");

    function showRecent() {
        if (!recent) {
            return;
        }
        const names = chosen();
        let left = 0;
        for (const button of recent.querySelectorAll("button")) {
            button.hidden = names.includes(button.dataset.nickname);
            left += button.hidden ? 0 : 1;
        }
        recent.hidden = left === 0;
    }

    function full() {
        if (chosen().length < max) {
            return false;
        }
        show(`받는 사람은 한 번에 ${max}명까지 지정할 수 있습니다.`, true);
        return true;
    }

    function addChip(nickname) {
        const item = document.createElement("li");
        item.className = "recipient-chip inline-flex items-center gap-1 rounded-full bg-indigo-50 py-1 pl-3 pr-1 text-sm text-indigo-800 ring-1 ring-inset ring-indigo-200";
        const name = document.createElement("span");
        name.textContent = nickname;
        const field = document.createElement("input");
        field.type = "hidden";
        field.name = "recipients";
        field.value = nickname;
        const remove = document.createElement("button");
        remove.type = "button";
        remove.dataset.remove = "";
        remove.className = "flex h-6 w-6 items-center justify-center rounded-full text-indigo-600 hover:bg-indigo-100";
        remove.setAttribute("aria-label", `${nickname} 빼기`);
        remove.textContent = "×";
        item.append(name, field, remove);
        list.append(item);
        wireRemove(remove);
        showRecent();
    }

    function wireRemove(button) {
        button.hidden = false;
        button.addEventListener("click", () => {
            button.closest("li").remove();
            showRecent();
            input.focus();
        });
    }

    async function addTyped() {
        const nickname = input.value.trim();
        if (!nickname) {
            return;
        }
        if (chosen().includes(nickname)) {
            show(`${nickname}님은 이미 추가했습니다.`, true);
            return;
        }
        if (full()) {
            return;
        }
        add.disabled = true;
        try {
            const url = new URL(checkUrl, window.location.href);
            url.searchParams.set("nickname", nickname);
            const response = await fetch(url, { headers: { Accept: "application/json" }, credentials: "same-origin" });
            const answer = response.ok ? await response.json() : null;
            if (answer?.available) {
                addChip(answer.nickname);
                input.value = "";
                show(`${answer.nickname}님을 추가했습니다.`, false);
            } else {
                show(answer ? `${nickname}: 쪽지를 받을 수 없는 회원입니다.` : "확인하지 못했습니다. 다시 시도해 주세요.", true);
            }
        } catch {
            show("확인하지 못했습니다. 다시 시도해 주세요.", true);
        } finally {
            add.disabled = false;
            input.focus();
        }
    }

    // From here on the names go as hidden fields; the text box is only for typing. Names the server filled in
    // (a reply, a form sent back with an error) get their remove buttons.
    input.removeAttribute("name");
    for (const button of list.querySelectorAll("button[data-remove]")) {
        wireRemove(button);
    }
    recent?.addEventListener("click", event => {
        const button = event.target.closest("button");
        if (button && !full()) {
            addChip(button.dataset.nickname);
            show(`${button.dataset.nickname}님을 추가했습니다.`, false);
            input.focus();
        }
    });
    showRecent();
    add.hidden = false;
    add.addEventListener("click", addTyped);
    input.addEventListener("keydown", event => {
        if (event.key === "Enter") {
            event.preventDefault();
            addTyped();
        }
    });
    picker.closest("form").addEventListener("submit", event => {
        if (input.value.trim()) {
            event.preventDefault();
            show("입력한 닉네임을 먼저 '추가'하거나 지워 주세요.", true);
        }
    });
}
