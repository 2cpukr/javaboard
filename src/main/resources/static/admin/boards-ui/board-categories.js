"use strict";

// The categories of a board in its settings dialog (admin/boards.html, #board-categories): add, rename, move (▲▼) and
// delete rows. The list lives in the form's hidden "categories" field, a line each ("id", a tab, the name; no id for a
// new one), so the dialog's unsaved-changes check and 다른 게시판 설정 복사 see it like any other field; boards.js saves it.
// show() draws the rows after the field was filled, merge(own, other) adds another board's names to a list, and
// payload() gives what to save (a name typed but not added yet counts), and stored(categories) fills in what was saved.
window.boardCategories = (() => {
    const box = document.querySelector("#board-categories");
    const form = box.closest("form");
    const kept = form.elements.categories;
    const list = box.querySelector("[data-category-box]");
    const rows = box.querySelector("[data-category-rows]");
    const template = box.querySelector("[data-category-row]");
    const typed = box.querySelector("#new-category");
    const error = box.querySelector("[data-category-error]");

    const parse = text => (text ?? "").split("\n").filter(Boolean).map(line => {
        const at = line.indexOf("\t");
        return { id: line.slice(0, at), name: line.slice(at + 1) };
    });
    const write = items => items.map(item => `${item.id}\t${item.name}`).join("\n");
    const same = (one, other) => one.toLowerCase() === other.toLowerCase();
    const clean = text => text.replace(/\s+/g, " ").trim();

    function refuse(message) {
        error.textContent = message;
        error.hidden = !message;
    }

    function keep(items) {
        kept.value = write(items);
        show();
    }

    function show() {
        refuse("");
        list.hidden = form.elements.categoryMode.value === "OFF";
        const items = parse(kept.value);
        rows.hidden = items.length === 0;
        rows.replaceChildren(...items.map((item, index) => {
            const row = template.content.firstElementChild.cloneNode(true);
            const button = action => row.querySelector(`[data-action=${action}]`);
            row.querySelector("[data-name]").textContent = item.name;
            button("up").disabled = index === 0;
            button("down").disabled = index === items.length - 1;
            button("up").setAttribute("aria-label", `${item.name} 위로`);
            button("down").setAttribute("aria-label", `${item.name} 아래로`);
            button("rename").setAttribute("aria-label", `${item.name} 이름 변경`);
            button("delete").setAttribute("aria-label", `${item.name} 삭제`);
            return row;
        }));
    }

    function move(index, by) {
        const items = parse(kept.value);
        items.splice(index + by, 0, ...items.splice(index, 1));
        keep(items);
        const buttons = [...rows.children[index + by].querySelectorAll("[data-action=up], [data-action=down]")];
        (buttons[by < 0 ? 0 : 1].disabled ? buttons[by < 0 ? 1 : 0] : buttons[by < 0 ? 0 : 1]).focus();
    }

    function rename(row, index) {
        const field = row.querySelector("[data-rename]");
        const name = row.querySelector("[data-name]");
        field.value = name.textContent;
        field.hidden = false;
        name.hidden = true;
        field.focus();
        field.select();
        let done = false;
        const finish = save => {
            if (done) {
                return;
            }
            const items = parse(kept.value);
            const wanted = clean(field.value);
            if (save && wanted && items.some((item, other) => other !== index && same(item.name, wanted))) {
                refuse(`같은 이름의 카테고리가 있습니다: ${wanted}`);
                return;
            }
            done = true;
            if (save && wanted) {
                items[index].name = wanted;
            }
            keep(items);
        };
        field.addEventListener("blur", () => finish(true));
        field.addEventListener("keydown", event => {
            if (event.isComposing) {
                return;
            }
            if (event.key === "Enter" || event.key === "Escape") {
                // Enter must not send the dialog, Esc must not close it.
                event.preventDefault();
                finish(event.key === "Enter");
            }
        });
    }

    /** Adds the typed name; false when it is refused (already there). */
    function add() {
        const name = clean(typed.value);
        if (!name) {
            return true;
        }
        const items = parse(kept.value);
        if (items.some(item => same(item.name, name))) {
            refuse(`같은 이름의 카테고리가 있습니다: ${name}`);
            return false;
        }
        typed.value = "";
        keep([...items, { id: "", name }]);
        return true;
    }

    rows.addEventListener("click", event => {
        const button = event.target.closest("[data-action]");
        if (!button) {
            return;
        }
        const row = button.closest("li");
        const index = [...rows.children].indexOf(row);
        if (button.dataset.action === "delete") {
            keep(parse(kept.value).filter((item, other) => other !== index));
            typed.focus();
        } else if (button.dataset.action === "rename") {
            rename(row, index);
        } else {
            move(index, button.dataset.action === "up" ? -1 : 1);
        }
    });
    box.querySelector("[data-category-add]").addEventListener("click", () => {
        add();
        typed.focus();
    });
    typed.addEventListener("keydown", event => {
        if (event.key === "Enter" && !event.isComposing) {
            event.preventDefault();
            add();
        }
    });
    for (const radio of form.querySelectorAll("[name=categoryMode]")) {
        radio.addEventListener("change", show);
    }

    /** The own list with the other board's names it lacks at its end, as new ones. */
    function merge(own, other) {
        const items = parse(own);
        return write([...items, ...parse(other).filter(item => !items.some(mine => same(mine.name, item.name)))
            .map(item => ({ id: "", name: item.name }))]);
    }

    function payload() {
        if (form.elements.categoryMode.value !== "OFF") {
            add();
        }
        return parse(kept.value).map(item => ({ id: item.id || null, name: item.name }));
    }

    /** The list as the server stored it ([{ id, name }]). */
    const stored = categories => keep(categories);

    return { show, merge, payload, stored };
})();
