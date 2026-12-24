"use strict";

// A button that puts a prepared text (what is being answered) at the end of a text box, and is off while the text is
// there as it was put in. All from the button's attributes:
//   data-quote-for   the id of the text box
//   data-quote       the text to put in (starting with its own blank line)
// Hidden until this script runs. The cursor goes to the end of the writer's own words. A text box under the web editor
// is quoted into by the editor (its javaboardQuote, site-ui/editor.js, loaded before this).
for (const button of document.querySelectorAll("button[data-quote-for]")) {
    const box = document.getElementById(button.dataset.quoteFor);
    if (!box) {
        continue;
    }
    const { quote } = button.dataset;
    const plain = {
        has: () => box.value.includes(quote),
        put: () => {
            const at = box.value.length;
            box.value += quote;
            box.focus();
            box.setSelectionRange(at, at);
        },
    };
    const text = box.javaboardQuote ? box.javaboardQuote(quote) : plain;
    const update = () => {
        button.disabled = text.has();
    };

    button.addEventListener("click", () => {
        text.put();
        box.dispatchEvent(new Event("input", { bubbles: true }));
    });
    box.addEventListener("input", update);
    update();
    button.hidden = false;
}
