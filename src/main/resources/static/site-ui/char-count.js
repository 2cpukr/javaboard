"use strict";

// "1,842 / 2,000" by a text box (fragments/form :: charCount, every site page through fragments/head.html).
// Counts like the server (TextLengthLimit.count): a line break is one character, an emoji two. With the web editor the
// box is hidden and the editor keeps the plain text in it (site-ui/editor.js sends "input"), so formatting is not
// counted. From 90% of the limit the number turns amber, over it red.
(() => {
    const NEAR = 0.9;
    const format = new Intl.NumberFormat("ko-KR");

    function start(counter) {
        const box = document.getElementById(counter.dataset.charCountFor);
        if (!box) {
            return;
        }
        const max = Number(counter.dataset.charLimit);
        const value = counter.querySelector(".char-count-value");

        function update() {
            const length = box.value.replace(/\r\n/g, "\n").length;
            value.textContent = format.format(length);
            const over = length > max;
            const near = !over && length >= max * NEAR;
            counter.classList.toggle("text-faint", !over && !near);
            counter.classList.toggle("text-amber-600", near);
            counter.classList.toggle("text-rose-600", over);
            counter.classList.toggle("font-semibold", over || near);
        }

        box.addEventListener("input", update);
        // Where the count is inside the box's edge, a press beside it writes on too.
        counter.closest(".field-box")?.addEventListener("click", ({target}) => {
            if (target !== box) {
                box.focus();
            }
        });
        update();
        counter.hidden = false;
    }

    /** Starts the counters in {@code part} of the page, e.g. a form added later. */
    window.javaboardCharCount = part => part.querySelectorAll(".char-count[data-char-count-for]").forEach(start);

    function startAll() {
        window.javaboardCharCount(document);
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", startAll);
    } else {
        startAll();
    }
})();
