"use strict";

// The photos of the daily vote (templates/games/vote.html), one for each side.
// - What a side's photo button in the form chose, or the candidate being changed has, shows under the boxes as large and
//   cut as it will hang, to be changed or taken away there.
// - An administrator's "사진" closes by a press elsewhere or Escape; its "사진 넣기" shows the chosen photo in the same way
//   and sends it once agreed to (swap-parts.js).
// What is chosen is made ready to send and shown by chosen-photo.js, loaded before this.
(() => {
    const { ready, put, address, draw } = window.javaboardChosenPhoto;

    /** Asks with the photo as it will hang: cut beside the other side's, or the only one. */
    async function agreed(form, photo) {
        const desk = form.closest(".vote-desk");
        const shown = document.createElement("div");
        const picture = document.createElement("img");
        const two = desk.querySelectorAll(".vote-photo-put").length === 1;
        shown.className = "vote-chosen";
        shown.classList.toggle("is-two", two);
        picture.alt = "";
        shown.append(picture);
        await draw(picture, await address(photo));
        const row = getComputedStyle(document.querySelector("#vote-choice"));
        const inside = parseFloat(row.width) - 2 * parseFloat(getComputedStyle(document.querySelector("#vote-choice > *")).paddingLeft);
        shown.style.setProperty("--vote-wide", `${two ? (inside - 8) / 2 : inside}px`);
        desk.open = false;
        return window.askBox(desk.querySelector("summary"), `이 사진을 ${form.elements.side.value}에 넣을까요?`, { picture: shown });
    }

    document.addEventListener("change", async event => {
        const form = event.target.closest(".vote-photo-put");
        const file = form && event.target.files?.[0];
        if (!file) {
            return;
        }
        const photo = await ready(file, Number(form.dataset.maxBytes));
        put(event.target, photo);
        if (photo && form.isConnected) {
            if (await agreed(form, photo)) {
                form.requestSubmit();
            } else {
                put(event.target, null);
            }
        }
    });

    function closeDesks(except) {
        for (const desk of document.querySelectorAll(".vote-desk[open]")) {
            if (desk !== except) {
                desk.open = false;
            }
        }
    }

    document.addEventListener("click", event => closeDesks(event.target.closest(".vote-desk")));
    document.addEventListener("keydown", event => {
        const desk = event.key === "Escape" && document.querySelector(".vote-desk[open]");
        if (desk) {
            desk.open = false;
            desk.querySelector("summary").focus();
        }
    });

    const chosen = document.querySelector(".vote-chosen");
    /** The photos' box as they will hang: side by side, or the only one large. */
    function arrange() {
        const count = chosen.querySelectorAll(":scope > :not([hidden])").length;
        chosen.hidden = count === 0;
        chosen.classList.toggle("is-two", count === 2);
    }

    chosen?.querySelectorAll("[data-side]").forEach(box => {
        const input = document.getElementById(`files${box.dataset.side}`);
        const label = input.ariaLabel;
        window.javaboardChosenPhoto.box(box, input, there => {
            input.ariaLabel = there ? label.replace("넣기 (선택)", "바꾸기") : label;
            arrange();
        });
    });
})();
