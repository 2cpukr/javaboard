"use strict";

// A skin suggests settings (data-settings="name=value ..." on its button, e.g. 1:1 문의: always secret, own posts only).
// Choosing one in the board form changes them and lists what changed under the skin; choosing another first puts those back,
// unless they were changed by hand since. Back at the skin the board was opened with, nothing of it is changed.
// The line under the buttons (also 최신글 스킨's) says what the chosen one is for (data-about).
// boardSkinChange(form, labels) gives reset(), called when the form is filled (opened, or settings copied into it).
window.boardSkinChange = (form, labels) => {
    const fields = form.elements;
    const box = form.querySelector("#skin-changes");
    const list = box.querySelector("ul");
    const [title, note] = box.querySelectorAll("p");
    let openedSkin = "";
    // What the skin chosen now changed: [name, value before, value set].
    let changes = [];

    const suggested = skin => ([...fields.skin].find(button => button.value === skin)?.dataset.settings ?? "")
        .split(" ").filter(Boolean).map(pair => pair.split("=")).filter(([name]) => fields[name]);
    const isBox = name => fields[name].type === "checkbox";
    const read = name => isBox(name) ? String(fields[name].checked) : fields[name].value;

    function write(name, value) {
        if (isBox(name)) {
            fields[name].checked = value === "true";
        } else {
            fields[name].value = value; // Radio buttons as one field: picks the one with this value.
        }
    }

    /** What a new board has: the form as the page brought it. */
    function first(name) {
        const field = fields[name];
        if (isBox(name)) {
            return String(field.defaultChecked);
        }
        return field instanceof RadioNodeList ? [...field].find(radio => radio.defaultChecked)?.value : field.defaultValue;
    }

    function say(name, value) {
        if (isBox(name)) {
            return value === "true" ? "켬" : "끔";
        }
        const field = fields[name];
        return field instanceof RadioNodeList
            ? [...field].find(radio => radio.value === value)?.closest("label").textContent.trim() ?? value : value;
    }

    function line(name, before, value) {
        const item = document.createElement("li");
        const now = document.createElement("strong");
        now.textContent = say(name, value);
        item.append(`${(labels[name] ?? name).replace(/ 사용$/, "")}: `, ...(before === null ? [] : [`${say(name, before)} → `]), now,
            name === "listScope" && value === "OWN" ? " (다른 회원의 글이 안 보임)" : "");
        return item;
    }

    function show(heading, lines, end) {
        title.textContent = heading;
        note.textContent = end;
        list.replaceChildren(...lines);
        box.hidden = lines.length === 0;
        box.scrollIntoView({ block: "nearest" });
    }

    function change() {
        for (const [name, before, value] of changes) {
            if (read(name) === value) {
                write(name, before);
            }
        }
        const skin = fields.skin.value;
        const wanted = skin === openedSkin ? [] : suggested(skin);
        changes = wanted.map(([name, value]) => [name, read(name), value]).filter(([, before, value]) => before !== value);
        changes.forEach(([name, , value]) => write(name, value));
        if (changes.length || skin === openedSkin) {
            show("스킨과 함께 바뀌는 설정", changes.map(change => line(...change)), "스킨을 되돌리면 이 설정도 되돌아갑니다.");
            return;
        }
        // The board was saved with the other skin's settings; what they were before is not known.
        const left = suggested(openedSkin).filter(([name, value]) => read(name) === value && value !== first(name));
        show("앞 스킨의 설정이 남아 있습니다", left.map(([name, value]) => line(name, null, value)),
            "필요 없으면 다른 묶음에서 바꾸세요.");
    }

    function describe() {
        for (const choice of form.querySelectorAll(".skin-choice")) {
            const chosen = choice.querySelector("input:checked");
            const about = chosen?.dataset.about;
            choice.querySelector(".skin-about").textContent = about ? `${chosen.closest("label").textContent.trim()}: ${about}` : "";
        }
    }

    form.addEventListener("change", event => {
        if (event.target.name === "skin") {
            change();
        }
        if (event.target.closest(".skin-choice")) {
            describe();
        }
    });

    return {
        reset() {
            openedSkin = fields.skin.value;
            changes = [];
            box.hidden = true;
            describe();
        }
    };
};
