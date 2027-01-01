"use strict";

// A post's button that opens a form (a[data-form-window]: 투표 수정, 추첨 수정) shows it in a window over the post, which stays in
// view, instead of going to the form's page. The form is that page's own (form[data-window-form], its heading #form-title),
// which still opens in a new tab, without scripts, or when the window cannot be made. It is sent in place
// (board.js sendInPlace): why it is refused shows at its box (form-errors.js), or above the buttons when it is about no box, with all that was written, and once done the post is
// loaded again at the answer's address with data-done of the link as a toast. A window that is closed keeps what was
// written in it for the next press, but for one whose stored values were changed elsewhere by then (another mark in the
// form's box "shown", dto/common/ShownValues): it could not be saved, and opens with those of now. A button
// (button[data-form-window="address"]: 투표 on the post form, post-part.js) has no page to go to instead: it takes the form
// itself once the server found nothing wrong with it (event "javaboard:form-taken", the form as its detail) and may fill
// it as its window is made ("javaboard:form-opening"). A form may show what it makes before it is sent: its button
// button[data-window-preview="address"] (추첨). Loaded after board.js and the scripts of the forms.
for (const link of document.querySelectorAll("[data-form-window]")) {
    let dialog = null;
    let busy = false;
    link.addEventListener("click", async event => {
        if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) {
            return;
        }
        event.preventDefault();
        if (busy) {
            return;
        }
        busy = true;
        if (!dialog || shownIn(dialog)) {
            const page = await formPage(link);
            if (page && (!dialog || shownIn(page) !== shownIn(dialog))) {
                dialog?.remove();
                dialog = formWindow(link, page);
            }
        }
        busy = false;
        if (dialog) {
            dialog.showModal();
        } else if (link.href) {
            location.assign(link.href);
        } else {
            window.javaboardToast?.("창을 열지 못했습니다. 로그인되어 있는지 확인하고 다시 눌러 주세요.", link);
        }
    });
}

/** The link's page with its form; null when it did not come. */
async function formPage(link) {
    try {
        const response = await fetch(link.href ?? link.dataset.formWindow, {credentials: "same-origin", headers: {Accept: "text/html"}});
        const page = new DOMParser().parseFromString(await response.text(), "text/html");
        return page.querySelector("form[data-window-form]") ? page : null;
    } catch {
        return null;
    }
}

/** The mark of the stored values that the form in root shows; none for a form that adds something. */
function shownIn(root) {
    return root.querySelector("form[data-window-form] [name=shown]")?.value;
}

/** Gives the form's boxes ids of their own where the page has them already (the post form's title), or their labels name those. */
function ownIds(form) {
    for (const box of form.querySelectorAll("[id]")) {
        const {id} = box;
        if (document.getElementById(id)) {
            let own = `window-${id}`;
            while (document.getElementById(own)) { // Another window's, as a poll's and a giveaway's periods.
                own += "-";
            }
            form.querySelectorAll(`label[for="${id}"]`).forEach(label => { label.htmlFor = own; });
            box.id = own;
        }
    }
}

/** The window with the form of the link's page. */
function formWindow(link, page) {
    const form = page.querySelector("form[data-window-form]");
    const element = (tag, className, text = "") =>
        Object.assign(document.createElement(tag), {className, textContent: text});

    const dialog = element("dialog", "form-window");
    dialog.setAttribute("aria-labelledby", "form-window-title");
    const title = element("h2", "box-title", page.querySelector("#form-title").textContent);
    title.id = "form-window-title";
    const names = element("div", "min-w-0");
    names.append(title, element("p", "form-window-post", document.querySelector("#article-title")?.textContent.trim()));
    const close = element("button", "form-window-close", "×");
    close.type = "button";
    close.setAttribute("aria-label", "닫기");
    const head = element("header", "form-window-head");
    head.append(names, close);
    const note = page.querySelector("[data-window-note]");
    if (note) {
        form.prepend(note);
    }
    const problem = element("p", "form-window-problem");
    problem.setAttribute("role", "alert");
    problem.hidden = true;
    const foot = form.querySelector("[data-window-foot]");
    foot.prepend(problem);
    dialog.append(head, document.adoptNode(form));
    ownIds(form);
    document.body.append(dialog);
    link.dispatchEvent(new CustomEvent("javaboard:form-opening", {detail: form}));
    window.javaboardFolds?.(dialog);
    window.javaboardWhen?.start(dialog);
    window.javaboardPollForm?.(dialog);
    window.javaboardLadder?.start(dialog);

    close.addEventListener("click", () => dialog.close());
    foot.querySelector("a").addEventListener("click", event => {
        event.preventDefault();
        dialog.close();
    });

    function say(text) {
        problem.textContent = text;
        problem.hidden = !text;
    }
    /** Why the values are refused, at their boxes; what is about none of them above the buttons. */
    function refuse(answer, otherwise) {
        if (!window.javaboardFormErrors?.place(form, answer?.fields)) {
            say(answer?.error || otherwise);
        }
    }
    previewIn(dialog, form, say, refuse);

    let sending = false;
    form.addEventListener("submit", async event => {
        event.preventDefault();
        if (sending) {
            return;
        }
        sending = true;
        say("");
        if (window.javaboardUnsentNote?.(form) && !await window.askBox(event.submitter ?? foot, "쓰던 댓글이 지워집니다. 계속할까요?")) {
            sending = false;
            return;
        }
        const result = await sendInPlace(form);
        if (!result?.address) {
            sending = false;
            refuse(result, "보내지 못했습니다. 로그인되어 있는지 확인하고 다시 눌러 주세요.");
            return;
        }
        if (!link.href) {
            sending = false;
            link.dispatchEvent(new CustomEvent("javaboard:form-taken", {detail: form}));
            dialog.close();
            return;
        }
        window.dispatchEvent(new Event("javaboard:sent"));
        window.javaboardToastNext?.(link.dataset.done);
        // The same address with another place in it would not load the page again.
        history.replaceState(history.state, "", `${location.pathname}?made`);
        location.replace(result.address);
    });
    return dialog;
}

/**
 * The form's 미리보기: the address answers the form's values with what the post would show, which stands in the window in
 * place of the boxes until 돌아가기, nothing in it to be pressed; what is wrong with the values is said as when sending.
 */
function previewIn(dialog, form, say, refuse) {
    const open = form.querySelector("[data-window-preview]");
    if (!open) {
        return;
    }
    const title = dialog.querySelector("#form-window-title, .form-window-head h2");
    const name = title.textContent;
    const cancel = form.querySelector("[data-window-foot] a");
    const back = Object.assign(document.createElement("button"),
        {type: "button", className: cancel.className, textContent: "돌아가기", hidden: true});
    cancel.after(back);
    const box = Object.assign(document.createElement("div"), {className: "form-window-preview"});
    form.querySelector("[data-window-foot]").before(box);

    function show(shown) {
        box.replaceChildren(...shown);
        const on = shown.length > 0;
        form.classList.toggle("is-previewing", on);
        title.textContent = on ? open.textContent : name;
        open.hidden = cancel.hidden = on;
        back.hidden = !on;
        form.scrollTop = 0;
    }
    show([]);
    let asking = false;
    open.addEventListener("click", async () => {
        if (asking) {
            return;
        }
        asking = true;
        say("");
        let text = "";
        try {
            const response = await fetch(open.dataset.windowPreview, {method: "POST", body: new FormData(form),
                credentials: "same-origin", headers: {Accept: "text/html, application/json"}});
            text = await response.text();
        } catch {
            // Said below.
        }
        asking = false;
        const shown = new DOMParser().parseFromString(text, "text/html").querySelector("body > section");
        if (!shown || !dialog.open) {
            refuse(inPlaceAnswer(text), "미리보기를 받지 못했습니다. 로그인되어 있는지 확인하고 다시 눌러 주세요.");
            return;
        }
        // Only to be looked at, and no part of the form it stands in.
        shown.querySelectorAll("form").forEach(inner => inner.replaceWith(...inner.childNodes));
        shown.querySelectorAll("button, input").forEach(control => {
            control.disabled = true;
            control.removeAttribute("name");
            control.removeAttribute("form");
        });
        shown.removeAttribute("aria-labelledby");
        [shown, ...shown.querySelectorAll("[id]")].forEach(element => element.removeAttribute("id"));
        show([document.adoptNode(shown)]);
        back.focus();
    });
    back.addEventListener("click", () => {
        show([]);
        say("");
        open.focus();
    });
    dialog.addEventListener("close", () => show([]));
}
