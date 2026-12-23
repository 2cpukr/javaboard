"use strict";

// A button that puts a prepared text (what is being answered) at the end of a text box, and pressed again takes it
// out, as long as the writer has not changed it. All from the button's attributes:
//   data-quote-for   the id of the text box
//   data-quote       the text to put in (starting with its own blank line)
//   data-quote-put, data-quote-take   the button's words for each
// Hidden until this script runs. The cursor goes to the end of the writer's own words. A text box under the web editor
// is quoted into by the editor (its javaboardQuote, site-ui/editor.js, loaded before this).
for (const button of document.querySelectorAll("button[data-quote-for]")) {
    const box = document.getElementById(button.dataset.quoteFor);
    if (!box) {
        continue;
    }
    const { quote, quotePut, quoteTake } = button.dataset;
    const plain = {
        has: () => box.value.includes(quote),
        toggle: () => {
            const taking = plain.has();
            const at = taking ? box.value.indexOf(quote) : box.value.length;
            box.value = taking ? box.value.replace(quote, () => "") : box.value + quote;
            box.focus();
            box.setSelectionRange(at, at);
        },
    };
    const text = box.javaboardQuote ? box.javaboardQuote(quote) : plain;
    const label = () => {
        button.textContent = text.has() ? quoteTake : quotePut;
    };

    button.addEventListener("click", () => {
        text.toggle();
        box.dispatchEvent(new Event("input", { bubbles: true }));
    });
    box.addEventListener("input", label);
    label();
    button.hidden = false;
}
