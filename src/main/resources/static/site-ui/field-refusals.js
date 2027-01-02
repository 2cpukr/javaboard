"use strict";

// Why a box of a member's form was refused, in a small box right under it (field-box.js, as on the admin pages; user decision
// 2027-01-02): every refused box is red, and the one the cursor is in says why, over the page, so nothing moves.
// What was refused is as the page says it without this script: the box is aria-invalid="true" and names the words in
// aria-describedby, by an id with "-error" in it (fragments/form :: field, form-errors.js). Those words are then only read
// out. Words that no box names (about the form as a whole, files) stay where they are.
// A box that is changed is no longer refused, nor are those that share its words; words marked data-follows-typing are
// kept up by who wrote them (box-check.js).
(() => {
    if (!HTMLElement.prototype.showPopover) {
        return; // An old browser: the words stay under the box.
    }
    const REFUSED = ":is(input:not([type=hidden], [type=file]), select, textarea, fieldset)[aria-invalid=true]";
    const MARKED = ["border-rose-400", "bg-rose-50"];
    let told = null; // The refused box that the small box is about, with its words.
    let close = null;

    const shows = element => element.getClientRects().length > 0;
    const idsOf = box => (box.getAttribute("aria-describedby") ?? "").split(" ").filter(Boolean);
    const isWords = id => /-error(-|$)/.test(id);
    const wordsOf = box => idsOf(box).filter(isWords).map(id => document.getElementById(id)).filter(Boolean);
    const refused = () => [...document.querySelectorAll(REFUSED)].filter(box => wordsOf(box).length > 0);

    /** What stands for the box on the screen: the frame around it, if it has one; for a hidden one the web editor or the day's boxes (when-pick.js). */
    function standIn(box) {
        if (shows(box)) {
            return box.closest(".name-box, .field-box") ?? box;
        }
        const field = box.closest(".form-field, [data-field]") ?? box.parentElement;
        const other = box.matches("textarea") ? box.form?.querySelector(".rich-input") : field.querySelector(".when-parts");
        return other && shows(other) ? other : null;
    }

    /** Its reasons, a line each. An empty box only has to be filled in, whatever else its text would have to be. */
    function reason(box) {
        const lines = wordsOf(box).flatMap(words => {
            const items = [...words.querySelectorAll("li")];
            return items.length > 0 ? items.map(item => item.textContent)
                : [...words.childNodes].map(node => node.nodeName === "BR" ? "\n" : node.textContent).join("").split("\n");
        }).map(line => line.trim()).filter(Boolean);
        const empty = box.value === "" && lines.find(line => line.endsWith("입력하세요."));
        return empty || [...new Set(lines)].join("\n");
    }

    function hide() {
        close?.();
        told = close = null;
    }

    function tell(box) {
        const words = reason(box);
        const at = standIn(box);
        if (told?.box === box && told.words === words && told.at === at) {
            return;
        }
        hide();
        if (words && at) {
            told = { box, words, at };
            close = window.javaboardFieldBox(at.querySelector("input.when-box") ?? at, words, { read: false });
            const toast = document.querySelector(".site-toast");
            if (toast?.textContent === words) {
                toast.hidden = true; // Said on leaving the box (box-check.js).
            }
        }
    }

    const holding = (boxes, element) => boxes.find(box => box === element) ?? boxes.find(box => standIn(box)?.contains(element));

    /** Puts the words of every refused box away and tells those of the one the cursor is in. */
    function look() {
        const boxes = refused();
        for (const box of boxes) {
            wordsOf(box).forEach(words => words.classList.toggle("is-told-at-box", standIn(box) !== null));
        }
        const here = document.activeElement && holding(boxes, document.activeElement);
        if (here) {
            tell(here);
        } else if (told && (!boxes.includes(told.box) || document.activeElement !== document.body)) {
            hide(); // It would cover what is filled in next.
        }
    }

    function clear(box) {
        const words = wordsOf(box);
        for (const one of [...document.querySelectorAll("[aria-describedby]")].filter(other => wordsOf(other).some(each => words.includes(each)))) {
            const others = idsOf(one).filter(id => !isWords(id));
            if (others.length > 0) {
                one.setAttribute("aria-describedby", others.join(" "));
            } else {
                one.removeAttribute("aria-describedby");
            }
            if (one.classList.contains(MARKED[0])) {
                one.classList.remove(...MARKED);
                one.classList.add("border-slate-300", "bg-white");
            }
            one.setAttribute("aria-invalid", "false");
        }
        words.forEach(each => each.matches("[data-error], [role=status]") ? each.hidden = true : each.remove());
    }

    function changed({ target }) {
        const boxes = [...document.querySelectorAll("[aria-describedby*='-error']")].filter(box => wordsOf(box).length > 0);
        const box = holding(boxes, target);
        if (box && !wordsOf(box).some(words => "followsTyping" in words.dataset)) {
            clear(box);
        }
        // "전체 동의" ticks the others.
        boxes.filter(one => one.type === "checkbox" && one.checked).forEach(clear);
        look();
    }

    look();
    window.addEventListener("load", look);
    document.addEventListener("focusin", look);
    document.addEventListener("input", changed);
    document.addEventListener("change", changed);
    document.addEventListener("close", hide, true); // A window that is closed.
    new MutationObserver(look).observe(document.documentElement, { attributeFilter: ["aria-invalid"], subtree: true });
})();
