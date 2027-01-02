"use strict";

// A text written as plain text or in the web editor, whichever of two radio buttons (values TEXT and RICH) is chosen: 내 정보's
// 자기소개 (my-info.js) and a board's 양식·안내문 (admin/boards-ui/board-write-texts.js). box holds both: [data-plain] with the plain
// text box, and [data-editor-fields] with the editor (site-ui/editor.js, loaded before), its text box and its document. The
// editor starts from the words typed so far; going back to plain text keeps its words, and the editor what was formatted
// until the words change. What is hidden is not sent when it is a <fieldset>.
window.javaboardTextOrEditor = (box, radios) => {
    const plainPart = box.querySelector("[data-plain]");
    const editorPart = box.querySelector("[data-editor-fields]");
    const plain = plainPart.querySelector("textarea");
    const rich = editorPart.querySelector("textarea[name=content]");
    const inEditor = () => radios.value === "RICH";

    function show() {
        plainPart.hidden = plainPart.disabled = inEditor();
        editorPart.hidden = editorPart.disabled = !inEditor();
    }

    for (const radio of radios) {
        radio.addEventListener("change", event => {
            // Not when a script put the choice back (stored-forms.js): the texts are back as well.
            if (event.isTrusted && inEditor() && plain.value.trim() !== rich.value) {
                rich.javaboardOpen(null, plain.value);
            } else if (event.isTrusted && !inEditor()) {
                plain.value = rich.value;
            }
            show();
            (inEditor() ? rich : plain).dispatchEvent(new Event("input", { bubbles: true }));
        });
    }
    return {
        plain,
        rich,
        inEditor,
        /** Puts a text there: written in the editor when there is a document. */
        fill(text, written) {
            plain.value = text ?? "";
            rich.javaboardOpen(written, ""); // Plain text goes into it once it is chosen.
            radios.value = written ? "RICH" : "TEXT";
            show();
        },
    };
};
