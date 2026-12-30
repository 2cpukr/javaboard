"use strict";

// The photos of the daily vote (templates/games/vote.html), one for each side. What a side's photo button in the form chose,
// or the vote being changed has, shows on its side as large and cut as it will hang, to be changed or taken away there; an
// empty side has the place to put one. Taking away the last photo its member got points for is asked first (data-ask-paid).
// What is chosen is made ready to send and shown by chosen-photo.js, loaded before this.
(() => {
    const chosen = document.querySelector(".vote-chosen");
    const form = chosen?.closest("form");

    /** A new one's photos show while there is one; those of a vote being changed always. */
    function arrange() {
        const boxes = [...chosen.querySelectorAll("[data-side]")];
        if (form.id === "vote-new") {
            chosen.hidden = boxes.every(box => box.hidden);
        }
        if (form.dataset.askPaid) {
            const paid = boxes.filter(box => box.dataset.paid);
            const lost = paid.length > 0 && paid.every(box => box.hidden || document.getElementById(`files${box.dataset.side}`).files.length > 0);
            form.dataset.confirm = lost ? form.dataset.askPaid : "";
        }
    }

    chosen?.querySelectorAll("[data-side]").forEach(box => {
        const input = document.getElementById(`files${box.dataset.side}`);
        const label = input.ariaLabel;
        window.javaboardChosenPhoto.box(box, input, there => {
            input.ariaLabel = there ? label.replace("넣기 (선택)", "바꾸기") : label;
            arrange();
        });
    });
    document.getElementById("vote-change")?.scrollIntoView({ block: "nearest" });
})();
