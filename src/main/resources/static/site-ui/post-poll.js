"use strict";

// The poll that goes with a new post (board/write.html, fragments/poll.html :: withPost): "투표" in the last line opens the
// poll's form in a window over the page (form-window.js). Its values stay in the post form's hidden boxes poll.* and are
// sent with the post, which makes the poll; the line under the title says what is in them. One that came back refused, or
// with an unsent post (post-keep.js, loaded before this), is shown and changed the same way.
(() => {
    const line = document.querySelector(".post-poll");
    const add = document.querySelector(".post-poll-add");
    if (!line || !add) {
        return;
    }
    const values = line.querySelector(".post-poll-values");
    const title = line.querySelector(".post-poll-title");
    const box = name => values.querySelector(`[name="poll.${name}"]`);

    function show() {
        const none = !box("title");
        line.hidden = none;
        add.hidden = !none;
        if (none) {
            return;
        }
        title.textContent = box("title").value || "제목 없는 투표";
        const [, month, day] = /^\d+-(\d+)-(\d+)T/.exec(box("endsAt")?.value) ?? [];
        const until = Object.assign(document.createElement("span"), {
            className: "post-poll-until", textContent: month ? `, ${Number(month)}월 ${Number(day)}일 마감` : ""});
        line.querySelector(".post-poll-about")
            .replaceChildren(`항목 ${values.querySelectorAll('[name="poll.options"]').length}개`, until);
    }

    /** The boxes hold these [name, value] pairs, and nothing said about the ones before stays. */
    function put(pairs) {
        values.replaceChildren(...pairs.map(([name, value]) =>
            Object.assign(document.createElement("input"), {type: "hidden", name: `poll.${name}`, value})));
        document.getElementById("poll-error")?.remove();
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

    // A window made anew for a poll that is there already: after the page came back with it.
    add.addEventListener("javaboard:form-opening", event => {
        const form = event.detail;
        const options = [...form.querySelectorAll("[name=options]")];
        for (const {name, value} of values.querySelectorAll("input")) {
            const field = name.slice("poll.".length);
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
    line.querySelector(".post-poll-change").addEventListener("click", () => add.click());
    line.querySelector(".post-poll-remove").addEventListener("click", () => {
        put([]);
        add.focus();
    });
    show();
})();
