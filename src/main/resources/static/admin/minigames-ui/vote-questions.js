"use strict";

// The questions kept for A vs B (admin/minigame-vote-questions.html): adds, changes (in the row, which
// unfolds), deletes and puts back at once, and takes this part of the screen anew from the server; what is typed in the
// settings and in the forms not sent yet stays. sort-rows.js puts them in order, chosen-photo.js shows the photos chosen.
(() => {
    const request = window.adminApi.client("../api/admin/minigames/vote/questions");
    const page = window.adminApi.client(window.location.pathname);
    const labels = { choiceA: "A", choiceB: "B", filesA: "A 사진", filesB: "B 사진" };
    /** The lists whose 더 보기 was pressed. */
    const opened = new Set();
    const part = () => document.querySelector("#vote-questions");
    let busy = false;

    function open(more) {
        opened.add(more.dataset.more);
        more.previousElementSibling.querySelectorAll(":scope > li[hidden]").forEach(row => { row.hidden = false; });
        more.remove();
    }

    /** Ties the photo buttons of a form to the boxes that show what they chose. */
    function photos(form) {
        form.querySelectorAll("[data-side]").forEach(box => {
            const label = box.previousElementSibling;
            window.javaboardChosenPhoto.box(box, label.querySelector("input"), there => { label.hidden = there; });
        });
    }

    /** Unfolds the row into the form that changes it. */
    function unfold(row, form) {
        row.append(form);
        row.classList.add("is-editing");
        row.hidden = false;
    }

    function edit(row) {
        const form = document.querySelector("#vote-question-edit").content.firstElementChild.cloneNode(true);
        form.elements.choiceA.value = form.dataset.seenA = row.dataset.a;
        form.elements.choiceB.value = form.dataset.seenB = row.dataset.b;
        row.querySelectorAll("[data-photo]").forEach(photo => {
            form.querySelector(`[data-side=${photo.dataset.photo}]`).dataset.kept = photo.src;
        });
        unfold(row, form);
        photos(form);
        form.elements.choiceA.focus();
    }

    function fold(form) {
        const row = form.closest("li");
        form.remove();
        row.classList.remove("is-editing");
        row.querySelector("[data-edit]").focus();
    }

    /** Takes the part anew; done is the form that was just sent, the others stay as they are. */
    async function refresh(done) {
        const fresh = new DOMParser().parseFromString(await page("", { html: true }), "text/html").querySelector("#vote-questions");
        const adding = document.querySelector("#vote-question-new");
        const editing = [...part().querySelectorAll(".vote-question-edit")].filter(form => form !== done)
            .map(form => [form.closest("li").dataset.id, form]);
        part().replaceChildren(...fresh.childNodes);
        part().querySelectorAll("[data-more]").forEach(more => opened.has(more.dataset.more) && open(more));
        if (adding === done) {
            photos(document.querySelector("#vote-question-new"));
        } else {
            document.querySelector("#vote-question-new").replaceWith(adding);
        }
        for (const [id, form] of editing) {
            const row = part().querySelector(`.vote-questions > [data-id="${id}"]`);
            if (row) {
                unfold(row, form);
            }
        }
    }

    // Sends a change, that of a form or of a button, and shows the list as it is then; failed(error) tells what was refused.
    async function change(send, message, { failed = window.adminNotice.failed, form = null } = {}) {
        if (busy) {
            return false;
        }
        busy = true;
        try {
            await send();
        } catch (error) {
            failed(error);
            return false;
        } finally {
            busy = false;
        }
        await refresh(form).then(() => window.adminNotice.show(message), () => window.adminNotice.reloadWith(message));
        return true;
    }

    /** Sends a form with its photos; resolves to whether it was taken. */
    async function sent(form, path, errors, message) {
        errors.hidden = true;
        const ready = await Promise.all([...form.querySelectorAll("[type=file]")].map(input => input.javaboardReady()));
        if (ready.includes(false)) {
            return false;
        }
        const body = new FormData(form);
        if (path) {
            body.set("seenA", form.dataset.seenA);
            body.set("seenB", form.dataset.seenB);
        }
        return change(() => request(path, { method: "POST", body }), message,
            { form, failed: error => window.adminApi.showErrors(errors, error, labels, form) });
    }

    document.addEventListener("submit", async event => {
        const form = event.target;
        if (form.id === "vote-question-new") {
            event.preventDefault();
            if (await sent(form, "", document.querySelector("#vote-question-errors"), "맨 위에 추가했습니다.")) {
                part().querySelector("[name=choiceA]")?.focus({ preventScroll: true });
            }
        } else if (form.matches(".vote-question-edit")) {
            event.preventDefault();
            const id = form.closest("li").dataset.id;
            if (await sent(form, id, form.querySelector("[role=alert]"), "질문을 고쳤습니다.")) {
                part().querySelector(`[data-id="${id}"] [data-edit]`)?.focus({ preventScroll: true });
            }
        }
    });

    document.addEventListener("click", async event => {
        const button = event.target.closest("#vote-questions button");
        const row = button?.closest("li");
        if (button?.dataset.more) {
            const next = button.previousElementSibling.querySelector("li[hidden]");
            open(button);
            next.querySelector("button")?.focus({ preventScroll: true });
        } else if (button && "edit" in button.dataset) {
            edit(row);
        } else if (button && "cancel" in button.dataset) {
            fold(button.form);
        } else if (button && "delete" in button.dataset) {
            const at = [...row.parentElement.children].indexOf(row);
            if (await window.askBox(button, `'${row.dataset.text}'을(를) 삭제할까요?`)
                && await change(() => request(row.dataset.id, { method: "DELETE" }), "질문을 삭제했습니다.")) {
                const left = part().querySelectorAll("[data-delete]");
                (left[at] ?? left[left.length - 1])?.focus({ preventScroll: true });
            }
        } else if (button && "again" in button.dataset) {
            await change(() => request(`${row.dataset.id}/again`, { method: "POST" }), "맨 뒤에 다시 넣었습니다.");
        }
    });

    photos(document.querySelector("#vote-question-new"));
})();
