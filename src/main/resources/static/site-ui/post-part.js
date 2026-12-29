"use strict";

// What goes with a new post (board/write.html, fragments/post-part.html): its poll, its giveaway or ladder. The buttons in the
// last line open its form in a window over the page (form-window.js). Its values stay in the post form's hidden boxes
// (poll.*, giveaway.*) and are sent with the post, which makes it; a line under the title says what is in them. One that came
// back refused, or with an unsent post (post-keep.js, loaded before this), is shown and changed the same way.
for (const line of document.querySelectorAll(".post-part")) {
    const kind = line.dataset.part;
    const add = document.querySelector(`.post-part-add[data-part="${kind}"]`);
    const values = line.querySelector(".post-part-values");
    const title = line.querySelector(".post-part-title");
    const box = name => values.querySelector(`[name="${kind}.${name}"]`);
    const value = name => box(name)?.value ?? "";
    const isLadder = () => value("method") === "LADDER";

    /** Its name, a little about it, and the word after its last day. */
    const described = {
        poll: () => [value("title") || "제목 없는 투표", `항목 ${values.querySelectorAll('[name="poll.options"]').length}개`, "마감"],
        giveaway: () => [isLadder() ? `추첨: 사다리(${window.javaboardLadder.words(value("ladderResults"), Number(value("winners")))})`
            : `추첨: ${value("method") === "RANDOM" ? "무작위" : "선착순"}`, `${value("winners")}명`, "까지"]
    };

    function show() {
        const none = !box("endsAt");
        line.hidden = none;
        add.hidden = !none;
        if (none) {
            return;
        }
        const [name, about, end] = described[kind]();
        title.textContent = name;
        const [, month, day] = /^\d+-(\d+)-(\d+)T/.exec(value("endsAt")) ?? [];
        const until = Object.assign(document.createElement("span"), {
            className: "post-part-until", textContent: month ? `, ${Number(month)}월 ${Number(day)}일${end === "까지" ? "" : " "}${end}` : ""});
        line.querySelector(".post-part-about").replaceChildren(about, until);
    }

    /** The boxes hold these [name, value] pairs, and nothing said about the ones before stays. */
    function put(pairs) {
        values.replaceChildren(...pairs.map(([name, value]) =>
            Object.assign(document.createElement("input"), {type: "hidden", name: `${kind}.${name}`, value})));
        line.querySelector(".post-part-error")?.remove();
        title.removeAttribute("aria-describedby");
        show();
        // The page asks before it is left (post-keep.js).
        line.dispatchEvent(new Event("input", {bubbles: true}));
    }

    add.addEventListener("javaboard:form-taken", event => {
        put([...new FormData(event.detail)].filter(([name, value]) => !name.startsWith("_")
            && !(name === "options" && value.trim() === "")));
        title.focus();
    });

    // A window made anew for one that is there already: after the page came back with it.
    add.addEventListener("javaboard:form-opening", event => {
        const form = event.detail;
        const options = [...form.querySelectorAll("[name=options]")];
        for (const {name, value} of values.querySelectorAll("input")) {
            const field = name.slice(kind.length + 1);
            if (field === "options") {
                options.shift().value = value;
                continue;
            }
            for (const one of form.querySelectorAll(`[name="${field}"]`)) {
                if (one.type === "radio") {
                    one.checked = one.value === value;
                } else {
                    one.value = value;
                }
            }
        }
    });

    title.addEventListener("click", () => add.click());
    line.querySelector(".post-part-change").addEventListener("click", () => add.click());
    line.querySelector(".post-part-remove").addEventListener("click", () => {
        put([]);
        add.focus();
    });
    show();
}
