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

// The message form (messages/write.html).
const writing = document.querySelector("form.message-write");
if (writing) {
    const title = writing.querySelector("#title");
    const body = writing.querySelector("#message-body");
    // Not on a touch screen: moving the cursor there opens the keyboard over the form.
    const movesCursor = window.matchMedia("(hover: hover)").matches;
    const input = receiverBox(writing, () => {
        if (movesCursor && !title.value) {
            title.focus();
        }
    });
    if (movesCursor) {
        // The cursor starts at what was refused, or at the first thing still to be written.
        const refused = writing.querySelector("[aria-invalid=true]");
        (refused ?? (input && !input.parentElement.querySelector("li") ? input : title.value ? body : title)).focus();
    }

    // What is written is not lost to a press elsewhere: the links and 닫기 of this window ask first, and so does the page
    // that opened it when it wants another page here (common.js); its ✉ link only brings the window to the front, as it
    // was. The browser asks by itself for its own buttons (✕, reload).
    const inbox = document.querySelector('.message-tab[href$="/messages/inbox"]');
    let leaving = false;
    let asking = false;
    let field = null;
    writing.addEventListener("focusin", event => {
        field = event.target.matches("input, textarea") ? event.target : field;
    });
    const unsent = () => !leaving && (body.value.trim() !== "" || title.value !== title.defaultValue);
    let leave;
    const askToLeave = async (near, how) => {
        leave = how;
        if (!asking) {
            asking = true;
            leaving = await window.askBox(near, "쓰던 쪽지를 지우고 나갈까요?");
            asking = false;
            if (leaving) {
                leave();
            } else if (movesCursor) {
                // Back to writing where they were.
                field?.focus();
            }
        }
    };
    document.addEventListener("click", event => {
        const way = event.target.closest("a[href], #popup-close");
        if (way && unsent() && !event.ctrlKey && !event.metaKey && !event.shiftKey) {
            event.preventDefault();
            event.stopPropagation();
            askToLeave(way, () => way.click());
        }
    }, true);
    window.javaboardWriting = address => {
        if (!unsent()) {
            return false;
        }
        if (address !== inbox.href) {
            askToLeave(document.querySelector('.message-tab[aria-current="page"]'), () => {
                location.href = address;
            });
        }
        return true;
    };
    window.addEventListener("beforeunload", event => {
        if (unsent()) {
            event.preventDefault();
            event.returnValue = "";
        }
    });
    // On the document, so the form has held the message back first when a receiver is still being checked.
    document.addEventListener("submit", event => {
        if (event.target === writing && !event.defaultPrevented) {
            leaving = true;
        }
    });
}

// The receivers of a new message: the exact nicknames typed go in as names in the box, on Enter, Tab or leaving it (several
// with commas between them) and at the latest when the message is sent. Each is checked with the server meanwhile, and one
// that cannot receive messages goes back to be corrected. The form sends them as hidden "recipients" fields; without this
// script the text box itself is sent as one receiver. Returns the text box, or null in an answer, whose receiver is set.
// picked() is called when a member lately written to was picked.
function receiverBox(form, picked) {
    const box = form.querySelector("#recipient-box");
    if (!box) {
        return null;
    }
    const input = box.querySelector("#recipient-input");
    const list = box.querySelector("#recipient-list");
    const status = form.querySelector("#recipient-status");
    const recent = form.querySelector("#recipient-recent");
    const max = Number(box.dataset.max);
    // The checks still going on.
    let checks = Promise.resolve();
    let checking = 0;

    const chosen = () => [...list.querySelectorAll("input[name=recipients]")].map(field => field.value);

    // Something to do differently shows; "added" is only read out, as the name itself appears.
    function show(message, error) {
        status.textContent = message;
        status.classList.toggle("sr-only", !error);
        status.classList.toggle("text-rose-700", error);
        status.classList.toggle("text-slate-500", !error);
    }

    // Members lately written to: one tap adds them. Those already chosen are left out of the row.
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

    function fits(more) {
        if (chosen().length + more <= max) {
            return true;
        }
        show(`받는 사람은 한 번에 ${max}명까지 지정할 수 있습니다.`, true);
        return false;
    }

    function add(nickname) {
        const name = form.querySelector("#receiver-name").content.firstElementChild.cloneNode(true);
        name.querySelector("span").textContent = nickname;
        name.querySelector("input").value = nickname;
        name.querySelector("[data-remove]").setAttribute("aria-label", `${nickname} 빼기`);
        list.append(name);
        wireRemove(name);
        return name;
    }

    function wireRemove(name) {
        const button = name.querySelector("[data-remove]");
        button.hidden = false;
        button.addEventListener("click", () => {
            name.remove();
            showRecent();
            input.focus();
        });
    }

    function addTyped() {
        const typed = new Set(input.value.split(",").map(name => name.trim()));
        const nicknames = [...typed].filter(name => name && !chosen().includes(name));
        if (!fits(nicknames.length)) {
            return;
        }
        input.value = "";
        if (nicknames.length) {
            checks = Promise.all([checks, check(nicknames.map(add), nicknames)]);
        }
    }

    async function check(names, nicknames) {
        checking += 1;
        show("", false);
        showRecent();
        let refused;
        let why;
        try {
            const answers = await Promise.all(nicknames.map(canReceive));
            refused = nicknames.filter((nickname, n) => !answers[n] && names[n].isConnected);
            why = `${refused.join(", ")}: 쪽지를 받을 수 없는 회원입니다.`;
        } catch {
            refused = nicknames;
            why = "확인하지 못했습니다. 다시 시도해 주세요.";
        }
        checking -= 1;
        if (!refused.length) {
            show(`${nicknames.join(", ")}님을 추가했습니다.`, false);
            return;
        }
        // Back into the text box, unless the next one is being typed there: then it stays in the box, and is refused on sending.
        if (!input.value) {
            names.filter((name, n) => refused.includes(nicknames[n])).forEach(name => name.remove());
            input.value = refused.join(", ");
            showRecent();
        }
        show(why, true);
    }

    async function canReceive(nickname) {
        const url = new URL(box.dataset.checkUrl, location.href);
        url.searchParams.set("nickname", nickname);
        const response = await fetch(url, { headers: { Accept: "application/json" }, credentials: "same-origin" });
        return (await response.json()).available;
    }

    // From here on the names go as hidden fields; the text box is only for typing. Names the server filled in (from a
    // member's name, a form sent back with an error) get their remove buttons.
    input.removeAttribute("name");
    [...list.children].forEach(wireRemove);
    showRecent();
    recent?.addEventListener("click", event => {
        const button = event.target.closest("button");
        if (button && fits(1)) {
            add(button.dataset.nickname);
            showRecent();
            show(`${button.dataset.nickname}님을 추가했습니다.`, false);
            picked();
        }
    });
    box.addEventListener("click", event => {
        if (event.target === box) {
            input.focus();
        }
    });
    input.addEventListener("keydown", event => {
        if (event.key === "Enter") {
            event.preventDefault();
        }
        // The first press while a Korean syllable is being put together only finishes it; the key comes again.
        if (event.isComposing) {
            return;
        }
        if (event.key === "Enter") {
            addTyped();
        } else if (event.key === "Tab" && !event.shiftKey && (input.value.trim() || list.children.length)) {
            // Past the members lately written to.
            event.preventDefault();
            form.querySelector("#title").focus();
        }
    });
    input.addEventListener("blur", () => {
        // Going to another window, say to look the nickname up, is not leaving the box.
        if (document.activeElement !== input) {
            addTyped();
        }
    });
    let waiting = false;
    form.addEventListener("submit", async event => {
        if (!input.value.trim() && !checking) {
            return;
        }
        event.preventDefault();
        if (waiting) {
            return;
        }
        waiting = true;
        addTyped();
        await checks;
        waiting = false;
        if (input.value.trim()) {
            input.focus();
        } else {
            form.requestSubmit(event.submitter);
        }
    });
    return input;
}
