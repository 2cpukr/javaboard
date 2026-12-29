"use strict";

// A post's button that opens a form (a[data-form-window]: 투표 수정, 나눔 수정) shows it in a window over the post, which stays in
// view, instead of going to the form's page. The form is that page's own (form[data-window-form], its heading #form-title),
// which still opens in a new tab, without scripts, or when the window cannot be made. It is sent in place
// (board.js sendInPlace): why it is refused shows above its buttons with all that was written, and once done the post is
// loaded again at the answer's address with data-done of the link as a toast. A window that is closed keeps what was
// written in it for the next press, but for one whose stored values were changed elsewhere by then (another mark in the
// form's box "shown", dto/common/ShownValues): it could not be saved, and opens with those of now. A button
// (button[data-form-window="address"]: 투표 on the post form, post-part.js) has no page to go to instead: it takes the form
// itself once the server found nothing wrong with it (event "javaboard:form-taken", the form as its detail) and may fill
// it as its window is made ("javaboard:form-opening") or each time it is shown ("javaboard:form-shown"). Loaded after
// board.js and the scripts of the forms.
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
            link.dispatchEvent(new CustomEvent("javaboard:form-shown", {detail: dialog.querySelector("form")}));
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
            say(result?.error || "보내지 못했습니다. 로그인되어 있는지 확인하고 다시 눌러 주세요.");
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
