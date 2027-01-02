"use strict";

// Boxes that take members by nickname (fragments/name-box): what is typed goes in as a name on Enter, on "추가" or on leaving
// the box, and Enter there does not send the form. A .name-box with data-one is about one member and is looked after
// here; the receivers of a message are messages.js's own, with the same "추가" (javaboardPutButton).
(() => {
    // "추가" shows while something is typed. Leaving the box puts it in (and ends a Korean syllable still being put together);
    // then() says where the cursor goes from there.
    window.javaboardPutButton = (input, then) => {
        const button = input.parentElement.querySelector("[data-put]");
        const show = () => {
            button.hidden = input.hidden || input.value.trim() === "";
        };
        input.addEventListener("input", show);
        // The cursor stays in the box until the click.
        button.addEventListener("mousedown", event => event.preventDefault());
        button.addEventListener("click", () => {
            input.blur();
            then();
        });
        show();
        return show;
    };

    // Going to another window, say to look the nickname up, is not leaving the box.
    window.javaboardWhenLeft = (input, put) => input.addEventListener("blur", () => {
        if (document.activeElement !== input) {
            put();
        }
    });

    function oneName(box) {
        const input = box.querySelector("input");
        const form = input.form;
        const status = box.nextElementSibling;
        const template = box.querySelector("template");
        let name = null;

        function say(message, error) {
            status.textContent = message;
            status.classList.toggle("sr-only", !error);
            box.classList.toggle("name-box-refused", error);
            box.classList.toggle("field-box", !error);
            status.id ||= `${input.id}-status-error`;
            const others = (input.getAttribute("aria-describedby") ?? "").split(" ").filter(id => id && id !== status.id);
            input.setAttribute("aria-describedby", [...error ? [status.id] : [], ...others].join(" "));
            input.setAttribute("aria-invalid", String(error));
        }

        // The text box keeps the nickname for the form; the name stands in its place.
        function put() {
            const nickname = input.value.trim();
            if (name || !nickname) {
                return false;
            }
            input.value = nickname;
            name = template.content.querySelector(".name-chip").cloneNode(true);
            name.querySelector("span").textContent = nickname;
            const remove = name.querySelector("[data-remove]");
            remove.hidden = false;
            remove.setAttribute("aria-label", `${nickname} 빼기`);
            remove.addEventListener("click", () => {
                takeOut();
                input.value = "";
                showPut();
                input.focus();
            });
            box.prepend(name);
            input.hidden = true;
            showPut();
            return true;
        }

        function takeOut() {
            name?.remove();
            name = null;
            input.hidden = false;
            showPut();
        }

        async function check() {
            const asked = name;
            const nickname = input.value;
            say("", false);
            let refused;
            try {
                const url = new URL(box.dataset.checkUrl, location.href);
                url.searchParams.set("nickname", nickname);
                const response = await fetch(url, { headers: { Accept: "application/json" }, credentials: "same-origin" });
                refused = response.ok ? (await response.json()).refused : null;
            } catch {
                refused = null; // Sending the form says what is wrong.
            }
            if (name !== asked) {
                return;
            }
            if (!refused) {
                say(`${nickname}님을 넣었습니다.`, false);
                return;
            }
            takeOut();
            say(`${nickname}: ${refused}`, true);
            // Back to correct it, unless the next box is being written already.
            const now = document.activeElement;
            if (!now?.value || now.matches("[type=radio], [type=checkbox]")) {
                input.focus();
            }
        }

        function next() {
            const boxes = [...form.querySelectorAll("input:not([type=hidden]), select, textarea, button[type=submit]")];
            boxes.slice(boxes.indexOf(input) + 1).find(field => !field.disabled && field.getClientRects().length > 0)?.focus();
        }

        function enter() {
            if (put()) {
                check();
            }
            if (name) {
                next();
            }
        }

        const showPut = window.javaboardPutButton(input, next);
        window.javaboardWhenLeft(input, () => {
            if (put()) {
                check();
            }
        });
        input.addEventListener("input", () => say("", false));
        input.addEventListener("keydown", event => {
            if (event.key !== "Enter") {
                return;
            }
            event.preventDefault();
            // The press that only ends a Korean syllable; the key comes again.
            if (!event.isComposing) {
                enter();
            }
        });
        box.addEventListener("click", event => {
            if (event.target === box && !name) {
                input.focus();
            }
        });
        // A nickname that was there already goes in unasked, unless it is the one refused.
        if (input.getAttribute("aria-invalid") !== "true") {
            put();
        }
        // The form emptied, and perhaps filled again by its script in the same go.
        form.addEventListener("reset", () => {
            takeOut();
            say("", false);
            queueMicrotask(() => {
                const here = document.activeElement === input;
                if (put() && here) {
                    next();
                }
                showPut();
            });
        });
    }

    document.querySelectorAll(".name-box[data-one]").forEach(oneName);
})();
