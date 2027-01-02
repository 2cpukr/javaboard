"use strict";

// Who looks after a board or a group, by nickname (templates/admin/acl.html, used by acl.js): several names in one
// .name-box. What is typed goes in on Enter, on "추가", on leaving the box or on saving, once find(nickname) gives that
// member's row ({ subjectKey, label }); one that is refused stays typed with the reason under the box.
// adminAclKeepers({ box, find, changed }) gives fill(rows, readOnly), add(rows), rows() and settle(), which waits for the names still
// being looked up and says whether every one went in.
window.adminAclKeepers = ({ box, find, changed }) => {
    const input = box.querySelector("input");
    const status = box.nextElementSibling;
    const template = box.querySelector("template");
    const showPut = window.javaboardPutButton(input, () => input.focus());
    let keepers = new Map();
    let locked = false;
    let looking = null;
    // Counts the times the dialog was filled, so an answer for the resource shown before is dropped.
    let filled = 0;

    function say(message, error = false) {
        status.textContent = message;
        status.classList.toggle("sr-only", !error);
        box.classList.toggle("name-box-refused", error);
        box.classList.toggle("field-box", !error);
    }

    function draw() {
        box.querySelectorAll(":scope > .name-chip").forEach(chip => chip.remove());
        for (const row of keepers.values()) {
            const chip = template.content.querySelector(".name-chip").cloneNode(true);
            chip.querySelector("span").textContent = row.label;
            const remove = chip.querySelector("[data-remove]");
            remove.hidden = locked;
            remove.setAttribute("aria-label", `${row.label} 빼기`);
            remove.addEventListener("click", () => {
                keepers.delete(row.subjectKey);
                draw();
                say(`${row.label}님을 뺐습니다.`);
                input.focus();
            });
            input.before(chip);
        }
        changed();
    }

    async function look(nickname) {
        const asked = filled;
        try {
            const row = await find(nickname);
            if (asked === filled) {
                keepers.set(row.subjectKey, row);
                input.value = input.value.trim() === nickname ? "" : input.value;
                draw();
                say(`${row.label}님을 넣었습니다.`);
            }
            return true;
        } catch (error) {
            if (asked === filled) {
                say(`${nickname}: ${error.status ? error.message : window.adminApi.connectionError}`, true);
            }
            return false;
        } finally {
            looking = null;
            showPut();
        }
    }

    // One name at a time: Enter also leaves the box when the dialog closes, and saving asks again.
    function put() {
        const nickname = input.value.trim();
        if (nickname && !locked) {
            looking ??= look(nickname);
        }
    }

    window.javaboardWhenLeft(input, put);
    input.addEventListener("input", () => say(""));
    input.addEventListener("keydown", event => {
        if (event.key === "Enter") {
            event.preventDefault();
            // The press that only ends a Korean syllable; the key comes again.
            if (!event.isComposing) {
                put();
            }
        }
    });
    box.addEventListener("click", event => {
        if (event.target === box && !locked) {
            input.focus();
        }
    });

    function fill(rows, readOnly) {
        filled++;
        looking = null;
        locked = readOnly;
        keepers = new Map(rows.map(row => [row.subjectKey, row]));
        input.value = "";
        input.hidden = readOnly;
        say("");
        showPut();
        draw();
    }

    /** Puts in rows known already (who looks after the group). */
    function add(rows) {
        rows.forEach(row => keepers.set(row.subjectKey, row));
        draw();
        say(`${rows.map(row => row.label).join(", ")}님을 넣었습니다.`);
    }

    async function settle() {
        if (looking && !await looking) {
            return false;
        }
        put();
        return looking ? looking : true;
    }

    return { fill, add, settle, rows: () => [...keepers.values()] };
};
