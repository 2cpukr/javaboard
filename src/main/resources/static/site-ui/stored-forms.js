"use strict";

// For a page whose forms show what is stored: every admin page (admin/layout.html), 내 정보, the collections' pages, the
// ways notifications come, a poll. Opening it again neither shows what was stored before nor loses what was typed.
// - Back shows a page as it was left, though it may have been saved over since, here or elsewhere. One the browser kept
//   whole is loaded anew, unless a listener holds "javaboard:reopen" back (dialogs.js, for what a dialog holds unsaved).
//   In one the browser asks the server for again, it puts back what each box held then, touched or not: undone here.
// - What was typed comes back: in the other forms when one of them was saved, and on Back in all of them (refused, or lost
//   on its way, it is all there is). A box stored anew since it was typed in shows what is stored. A form the browser
//   sends does so by itself; a script loads the page again with javaboardStoredForms.reload() (adminNotice.reloadWith).
// It waits in this tab's sessionStorage, for the page loaded next and for this place in the tab's history, until this
// sign-in is over (common.js on other pages). Not kept: passwords, codes, files, what is in a dialog, a filter, a form that
// asks before it is left ([data-unsaved]), and one without a button to send it (a choice in it is saved at once). A settings
// form of the admin's ([data-kept], common-ui/setting-forms.js), which asks too, is kept only while something else of its
// page is saved: "javaboard:reload" tells that the page is loaded again for that.
// Loaded after kept-page.js and before the page's own scripts and the web editor, which start from what was put back. What
// a script takes for the stored value must therefore be the box's defaultValue, not its value.
(() => {
    const KEY = "javaboard-typed";
    /** For the page loaded next, whatever its place in the history. */
    const NEXT = "next";
    const MAX_AGE = 10 * 60 * 1000;
    const STUCK_AFTER = 10000;
    const loadedBy = performance.getEntriesByType("navigation")[0]?.type;
    /** Which sign-in the page is of: a number made of the CSRF cookie that comes with it (kept-page.js), not the cookie. */
    const signIn = [...document.cookie.split("; ").find(cookie => cookie.startsWith("XSRF-TOKEN=")) ?? ""]
        .reduce((sum, letter) => (sum * 31 + letter.charCodeAt(0)) | 0, 0);
    /** Never kept. Told now: the button that shows a password makes a plain text box of it (password-reveal.js). */
    const secret = new Set(document.querySelectorAll("[type=password], [type=file], [autocomplete=one-time-code]"));
    /** The boxes written in or chosen on this page. */
    const touched = new Set();
    /** The web editors' documents: what each started with, by its text box, and what the server sent, by its form. */
    const startedWith = new Map();
    const served = new Map([...document.querySelectorAll("input[name=contentDoc]")].map(box => [box.form, box.value]));
    /** The form a script sent last, unless it was written in or something else was pressed since: refused, then. */
    let sent = null;

    const isChoice = box => box.type === "checkbox" || box.type === "radio";
    /** The radio buttons one of which is chosen, or the box alone. */
    const group = box => box.type === "radio" && box.form
        ? [...box.form.elements].filter(other => other.type === "radio" && other.name === box.name) : [box];
    /** What the box holds and what the server put in it; of radio buttons, which one is chosen. */
    const holds = box => box.type === "radio" ? group(box).find(one => one.checked)?.value ?? null
        : isChoice(box) ? box.checked : box.value;
    const stored = box => box.type === "radio" ? group(box).find(one => one.defaultChecked)?.value ?? null
        : isChoice(box) ? box.defaultChecked
        : box.options ? ([...box.options].find(option => option.defaultSelected) ?? box.options[0])?.value : box.defaultValue;

    function put(box, value) {
        if (box.type === "radio") {
            group(box).forEach(one => { one.checked = one.value === value; });
        } else if (isChoice(box)) {
            box.checked = value;
        } else if (box.value !== value) {
            box.value = value;
        }
    }

    /** Things by their name and which one of that name it is. */
    function byName(things, nameOf) {
        const named = new Map();
        const counts = new Map();
        for (const thing of things) {
            const name = nameOf(thing);
            counts.set(name, (counts.get(name) ?? 0) + 1);
            named.set(`${name} ${counts.get(name)}`, thing);
        }
        return named;
    }

    const formsHere = () => byName(document.forms, form => `${form.getAttribute("id")} ${form.getAttribute("action")}`);
    const boxesOf = form => byName(form.elements, box => isChoice(box) ? `${box.name}=${box.value}` : box.name);
    const isKept = form => form !== sent && form.getAttribute("method") !== "get" && !form.closest("dialog")
        && !form.querySelector("[data-unsaved]") && form.querySelector("button:not([type]), [type=submit]");
    const isKeptOver = form => isKept(form) || form.hasAttribute("data-kept") && form !== sent;

    /** What was typed here and is not stored; over is what is stored instead. */
    function typed(keeps = isKept) {
        const found = [];
        for (const [formName, form] of formsHere()) {
            for (const [boxName, box] of keeps(form) ? boxesOf(form) : []) {
                if (!touched.has(box) || secret.has(box)) {
                    continue;
                }
                const isDocument = Boolean(box.javaboardDoc);
                const value = isDocument ? box.javaboardDoc() : holds(box);
                if (value !== (isDocument ? startedWith.get(box) : stored(box))) {
                    found.push({ form: formName, box: boxName, value, over: isDocument ? served.get(form) : stored(box), isDocument });
                }
            }
        }
        return found;
    }

    /** This place in the tab's history. Older browsers do not say: there nothing is kept for Back. */
    const here = () => window.navigation?.currentEntry?.key;

    /** All that waits, by the page it waits for: { signIn, <place>: { at, boxes } }. */
    function waiting() {
        try {
            const all = JSON.parse(window.sessionStorage.getItem(KEY));
            return all?.signIn === signIn ? all : { signIn };
        } catch (error) {
            return { signIn };
        }
    }

    function store(all) {
        try {
            window.sessionStorage.setItem(KEY, JSON.stringify(all));
        } catch (error) {
            // Storage refused or full: the page loads without it, as it would have.
        }
    }

    function keep(place, boxes) {
        const { [place]: before, ...others } = waiting();
        store(boxes.length ? { ...others, [place]: { at: Date.now(), boxes } } : others);
    }

    function take(place) {
        const { at, boxes } = waiting()[place] ?? { boxes: [] };
        keep(place, []);
        return place !== NEXT || Date.now() - at < MAX_AGE ? boxes : [];
    }

    function putBack(boxes) {
        const forms = formsHere();
        const back = [];
        for (const { form: formName, box: boxName, value, over, isDocument } of boxes) {
            const form = forms.get(formName);
            const box = form && boxesOf(form).get(boxName);
            if (!box || over !== (isDocument ? served.get(form) : stored(box))) {
                continue;
            }
            touched.add(box);
            if (isDocument) {
                // The editor starts from the document beside its text box; what it begins with is not what is stored.
                form.elements.contentDoc.value = value;
                startedWith.set(box, null);
                // Folded away (꾸미기's footer), it would not be seen to be there.
                box.closest("details")?.setAttribute("open", "");
            } else {
                put(box, value);
                back.push(group(box).find(one => one.checked) ?? box);
            }
        }
        // Once the page's scripts run, as if it had just been typed: counts, and boxes that depend on others.
        document.addEventListener("DOMContentLoaded", () => {
            for (const box of back) {
                box.dispatchEvent(new Event("input", { bubbles: true }));
                box.dispatchEvent(new Event("change", { bubbles: true }));
            }
        });
    }

    /** Some browsers put back what the boxes held before the scripts run, some between "load" and "pageshow". */
    function undoPutBack() {
        const boxes = [...document.querySelectorAll("input:not([type=hidden]), select, textarea")];
        boxes.forEach(box => put(box, stored(box)));
        window.addEventListener("load", () => {
            const drawn = boxes.map(holds);
            window.addEventListener("pageshow", () => boxes.forEach((box, at) => put(box, drawn[at])), { once: true });
        }, { once: true });
    }

    function touch({ target: box }) {
        if (box.javaboardDoc && !startedWith.has(box)) {
            startedWith.set(box, box.javaboardDoc()); // The editor has just started.
            return;
        }
        touched.add(box);
        if (box.form === sent) {
            sent = null;
        }
    }

    function reload() {
        keep(NEXT, typed(isKeptOver));
        window.dispatchEvent(new Event("javaboard:reload"));
        window.location.reload();
        // Until the new page is here, what is pressed would act on what was there before. It may never come: the reader
        // may choose to stay, or the network may be gone.
        document.body.inert = true;
        setTimeout(() => { document.body.inert = false; }, STUCK_AFTER);
    }

    const next = take(NEXT);
    // Of a hidden box nothing says what the server sent, so the browser is not to keep it.
    document.querySelectorAll("input[type=hidden]").forEach(box => { box.autocomplete = "off"; });
    if (loadedBy !== "navigate") {
        undoPutBack();
    }
    putBack(loadedBy === "back_forward" ? take(here()) : next);

    document.addEventListener("input", touch, true);
    document.addEventListener("change", touch, true);
    document.addEventListener("click", event => {
        if (event.target.closest?.("a, button, input[type=checkbox]")) {
            sent = null;
        }
    }, true);
    window.addEventListener("submit", event => {
        sent = event.target;
        if (event.defaultPrevented) {
            return; // Sent by a script.
        }
        if (sent.matches("[action$='/logout']")) {
            touched.clear();
            store({});
        }
        keep(NEXT, typed());
        sent = null;
    });
    window.addEventListener("pagehide", () => here() && keep(here(), typed()));
    window.addEventListener("pageshow", event => {
        // One of another sign-in is hidden by then (kept-page.js) and opens as whoever is here now sees it.
        if (event.persisted && !document.documentElement.hidden
            && window.dispatchEvent(new Event("javaboard:reopen", { cancelable: true }))) {
            reload();
        }
    });

    window.javaboardStoredForms = { reload };
})();
