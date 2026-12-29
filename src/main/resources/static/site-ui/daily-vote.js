"use strict";

// The photos of the daily vote (templates/games/vote.html), one for each side.
// - What a side's photo button in the form chose, or the candidate being changed has, shows under the boxes as large and
//   cut as it will hang, to be changed or taken away there.
// - An administrator's "사진" closes by a press elsewhere or Escape; its "사진 넣기" shows the chosen photo in the same way
//   and sends it once agreed to (swap-parts.js).
// A large photo is made smaller before it is sent (photo-turn.js); the server checks everything again.
(() => {
    const WIDTH = 1200;

    /** The photo to send in place of the chosen one; null, after saying why, when it cannot be sent. */
    async function ready(file, maxBytes) {
        const smaller = await window.javaboardShrinkPhoto(file, maxBytes, WIDTH);
        const best = smaller && smaller.size < file.size ? smaller : file;
        if (best.size <= maxBytes) {
            return best;
        }
        window.javaboardToast?.(`사진은 ${window.javaboardByteSize(maxBytes)}까지 올릴 수 있습니다.`);
        return null;
    }

    function put(input, file) {
        const files = new DataTransfer();
        if (file) {
            files.items.add(file);
        }
        input.files = files.files;
    }

    /** The photo's address for an img: data:, since the pages' Content-Security-Policy does not allow blob:. */
    const address = file => new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.addEventListener("load", () => resolve(reader.result));
        reader.addEventListener("error", () => reject(reader.error));
        reader.readAsDataURL(file);
    });

    /** Puts the photo into the img, once it can be measured; false when this browser cannot draw it (it is sent all the same). */
    async function draw(picture, src) {
        picture.nextElementSibling?.matches(".vote-chosen-none") && picture.nextElementSibling.remove();
        picture.hidden = false;
        picture.src = src;
        try {
            await picture.decode();
        } catch {
            picture.hidden = true;
            picture.insertAdjacentHTML("afterend", '<p class="vote-chosen-none">미리 볼 수 없는 사진입니다.</p>');
        }
    }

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
        const side = box.dataset.side;
        const input = document.getElementById(`files${side}`);
        const choice = document.getElementById(`choice${side}`);
        const name = box.querySelector(".vote-chosen-name");
        const gone = box.querySelector("[data-gone]");
        const label = input.ariaLabel;
        let last = null;
        let working = Promise.resolve(true);

        const names = () => {
            name.textContent = choice.value.trim() || `${side} 사진`;
        };

        async function show(src) {
            if (src) {
                await draw(box.querySelector("img"), src);
            }
            box.hidden = !src;
            input.ariaLabel = src ? label.replace("넣기 (선택)", "바꾸기") : label;
            arrange();
        }

        async function take() {
            const file = input.files[0];
            if (!file) {
                // Some browsers empty the box when choosing another is called off.
                put(input, last);
                return true;
            }
            const photo = await ready(file, Number(input.form.dataset.maxBytes));
            if (!photo) {
                put(input, last);
                return false;
            }
            last = photo;
            put(input, photo);
            await show(await address(photo));
            return true;
        }

        input.javaboardReady = () => working;
        input.addEventListener("change", () => {
            working = take();
            // One that could not be taken holds back only a submit already waiting for it: the one before stays.
            working.then(() => { working = Promise.resolve(true); });
        });
        choice.addEventListener("input", names);
        box.querySelector("[data-change]").addEventListener("click", () => input.click());
        box.querySelector("[data-remove]").addEventListener("click", () => {
            last = null;
            put(input, null);
            if (gone && box.dataset.kept) {
                gone.value = "true";
            }
            show(null);
            input.focus();
        });
        names();
        if (input.files.length) {
            working = take();
        } else {
            show(box.dataset.kept);
        }
    });
})();
