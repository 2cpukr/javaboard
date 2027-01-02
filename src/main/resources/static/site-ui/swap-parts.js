"use strict";

// Forms marked data-in-parts are sent where the reader is: the page the server answers with is not opened, only its parts
// marked data-part (each with an id) take the place of those here, and its data-toast is shown. What is typed elsewhere
// on the page and how far it is scrolled stay. The server does the same as without this script: it saves and leads to a page.
// A part marked data-keep, or something in a part that is so marked and has an id, stays as it is here: a form being filled in.
// A part marked data-part="inside" stays itself and takes only what is in it, for one that other scripts hold on to.
// An answer that is no such page (signed out, refused) loads this page again.
(() => {
    /** The last form sent, so that several picked quickly are saved in that order and only the last one's page is shown. */
    let sending = Promise.resolve();
    let sent = 0;

    const partsOf = page => new Map([...page.querySelectorAll("[data-part]")].map(part => [part.id, part]));

    /** The same thing as this one in the new parts: by its id, or by its name and value, or by its words for screen readers. */
    function again(element) {
        const same = element.id ? `#${CSS.escape(element.id)}`
            : element.name ? `[name="${CSS.escape(element.name)}"]${element.type === "radio" ? `[value="${CSS.escape(element.value)}"]` : ""}`
            : element.ariaLabel ? `[aria-label="${CSS.escape(element.ariaLabel)}"]` : null;
        return same && document.querySelector(`[data-part] ${same}`);
    }

    function show(page) {
        const fresh = partsOf(page);
        const here = partsOf(document);
        if (!here.size || [...here.keys()].some(id => !fresh.has(id))) {
            return false;
        }
        for (const link of page.querySelectorAll("head link[rel=stylesheet]")) {
            if (!document.querySelector(`link[rel=stylesheet][href="${CSS.escape(link.getAttribute("href"))}"]`)) {
                document.head.append(document.importNode(link));
            }
        }
        const focused = document.activeElement;
        here.forEach((part, id) => {
            if (part.hasAttribute("data-keep")) {
                return;
            }
            const next = document.importNode(fresh.get(id), true);
            for (const kept of part.querySelectorAll("[data-keep][id]")) {
                next.querySelector(`#${CSS.escape(kept.id)}`)?.replaceWith(kept);
            }
            if (part.dataset.part === "inside") {
                part.replaceChildren(...next.childNodes);
            } else {
                part.replaceWith(next);
            }
            window.javaboardAskFirst?.(part.isConnected ? part : next);
        });
        if (!focused.isConnected) {
            again(focused)?.focus({ preventScroll: true });
        }
        const wrong = [...here.keys()].map(id => document.querySelector(`#${CSS.escape(id)} :is(input, textarea)[aria-invalid=true]`)).find(Boolean);
        if (wrong) {
            wrong.scrollIntoView({ block: "center" });
            wrong.focus({ preventScroll: true });
        }
        const problem = page.querySelector(".collection-problem")?.textContent;
        window.javaboardToast?.((problem ?? page.querySelector("[data-toast]")?.textContent ?? "").trim());
        return true;
    }

    async function send(address, body, number) {
        try {
            const response = await fetch(address, { method: "POST", body, credentials: "same-origin" });
            const page = new DOMParser().parseFromString(await response.text(), "text/html");
            if (number === sent && !(response.ok && show(page))) {
                location.reload();
            }
        } catch {
            window.javaboardToast?.("연결이 끊겨 저장하지 못했습니다. 다시 해 주세요.");
        }
    }

    document.addEventListener("submit", event => {
        const form = event.target;
        if (event.defaultPrevented || !form.matches("form[data-in-parts]") || !document.querySelector("[data-part]")) {
            return;
        }
        event.preventDefault();
        const body = new FormData(form);
        // A button may lead elsewhere than its form.
        const address = event.submitter?.hasAttribute("formaction") ? event.submitter.formAction : form.action;
        const number = ++sent;
        sending = sending.then(() => send(address, body, number));
    });
})();
