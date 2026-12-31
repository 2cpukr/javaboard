"use strict";

// Says once, in a toast at the link, when the summary of a link comes: the server writes it only after the post is up
// (LinkSummaries), and a writer who sees nothing thinks it does not work. For a link that stands alone on a line and was
// not there at first, not in a secret post. From the script's own attributes:
//   data-link-note-for  the id of the text box; under the web editor it holds the plain text (site-ui/editor.js)
//   data-no-summary     the sites whose links get none
(() => {
    const {linkNoteFor, noSummary} = document.currentScript.dataset;
    const box = document.getElementById(linkNoteFor);
    if (!box) {
        return;
    }
    /** An address being typed is not there yet. */
    const STILL_MS = 600;
    const NOTE = ["글을 올리고 10초쯤 뒤 새로고침하면 AI\u00a0요약이 보이며, 상황에 따라 AI\u00a0요약이 없을 수도 있습니다."];
    const without = [location.hostname, "youtube.com", "youtu.be", "tiktok.com", ...noSummary.split(" ").filter(Boolean)];
    const secret = box.form?.querySelector("input[type=checkbox][name=secret]");
    let timer = 0;

    function summarised(line) {
        try {
            const {hostname} = new URL(line);
            return /^https?:\/\/\S+$/i.test(line) && !without.some(site => hostname === site || hostname.endsWith(`.${site}`));
        } catch {
            return false;
        }
    }
    const lines = () => box.value.split("\n").map(line => line.trim());

    /** Where the link stands: its paragraph in the web editor, its line of the text box. */
    function place(link) {
        const paragraph = [...box.form.querySelectorAll(".rich-input p")].find(p => p.textContent.trim() === link);
        if (paragraph) {
            const words = document.createRange();
            words.selectNodeContents(paragraph);
            return words;
        }
        const {top, left, width} = box.getBoundingClientRect();
        const {font, lineHeight, paddingTop, paddingLeft} = getComputedStyle(box);
        const pen = document.createElement("canvas").getContext("2d");
        pen.font = font;
        const rows = lines().slice(0, lines().indexOf(link) + 1)
            .reduce((sum, line) => sum + Math.max(Math.ceil(pen.measureText(line).width / (width - 2 * parseFloat(paddingLeft))), 1), 0);
        const bottom = top + parseFloat(paddingTop) + rows * parseFloat(lineHeight) - box.scrollTop;
        return {getBoundingClientRect: () => ({top: bottom, bottom, left, width: Math.min(width, 320)})};
    }

    const first = new Set(lines());
    box.addEventListener("input", function look() {
        clearTimeout(timer);
        timer = setTimeout(() => {
            const link = lines().find(line => !first.has(line) && summarised(line));
            if (link && !secret?.checked) {
                box.removeEventListener("input", look);
                window.javaboardToast?.(NOTE, place(link), box.form);
            }
        }, STILL_MS);
    });
})();
