"use strict";

// The popup form's two buttons for its picture (admin/popup-edit.html), beside that picture: the one uploaded, or the one
// image of the web editor. 이미지를 팝업에 채우기 keeps the popup's size and is on or off (off: the picture keeps its own
// size); 팝업을 이미지 비율로 keeps the width and sets the height to the picture's proportions plus the 닫기 bar, so filling
// it cuts nothing. The site draws it so (site-ui/popup.js, data-fill).
(() => {
    const BAR = 43; // The 닫기 bar's height until the preview has drawn one.

    function start(form) {
        const { width, height } = form.elements;
        const box = document.querySelector("#popup-fit");
        const fill = document.querySelector("#popup-fill");
        const background = document.querySelector("#background-preview");
        const tools = document.querySelector("#background-tools");
        const editor = document.querySelector("#rich-fields");
        let picture = null;

        const bar = () => document.querySelector("#popup-preview-screen iframe:last-child")?.contentDocument
            ?.querySelector("dialog.site-popup[open] .popup-bar")?.offsetHeight || BAR;

        function current() {
            if (form.elements.type.value === "TOP_BAR") {
                return null;
            }
            if (!background.hidden && background.getAttribute("src")) {
                return background;
            }
            const images = form.elements.contentFormat.value === "RICH"
                ? editor.querySelectorAll("[contenteditable] img:not(.ProseMirror-separator)") : [];
            return images.length === 1 ? images[0] : null;
        }

        function look() {
            picture = current();
            box.hidden = !picture;
            // Moved only from elsewhere: a button in it that is pressed would lose the focus.
            if (picture === background && box.parentElement !== tools) {
                tools.prepend(box);
            } else if (picture && picture !== background && box.previousElementSibling !== editor) {
                editor.after(box);
            }
        }

        const filled = () => fill.getAttribute("aria-pressed") === "true";

        function set(on) {
            fill.setAttribute("aria-pressed", String(on));
            form.dispatchEvent(new Event("change")); // The preview draws again.
        }

        fill.addEventListener("click", () => set(!filled()));
        document.querySelector("#popup-ratio").addEventListener("click", () => {
            if (!picture?.naturalWidth) {
                return;
            }
            const ratio = picture.naturalHeight / picture.naturalWidth;
            const wide = Math.min(Number(width.value) || picture.naturalWidth, (Number(height.max) - bar()) / ratio);
            width.value = Math.round(Math.max(Number(width.min), Math.min(wide, Number(width.max))));
            height.value = Math.round(Math.max(Number(height.min), Number(width.value) * ratio + bar()));
            set(true);
        });
        new MutationObserver(look).observe(background, { attributes: true, attributeFilter: ["src", "hidden"] });
        new MutationObserver(look).observe(editor, { childList: true, subtree: true });
        form.addEventListener("change", look);
        look();
        return { filled };
    }

    window.popupFit = { start };
})();
