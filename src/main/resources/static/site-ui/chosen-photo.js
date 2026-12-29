"use strict";

// Photos chosen for the two sides of an A vs B before they are sent: on its page (daily-vote.js) and among the questions
// kept for it on the admin screen (admin/minigames-ui/vote-questions.js). Loaded after byte-size.js and photo-turn.js.
// window.javaboardChosenPhoto:
// - ready(file, maxBytes) makes a large photo smaller; the server checks everything again.
// - put(input, file) leaves the file (null: none) in the input; address(file) is its address for an img.
// - draw(img, src) shows it.
// - box(box, input, shown) ties an input to the box that shows what it chose, or the photo there is already (data-kept):
//   an img, [data-change] and [data-remove] buttons and, when that one may go, a hidden input [data-gone]. shown(there)
//   is called as it comes and goes. input.javaboardReady() resolves, before sending, to whether the photo could be taken.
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

    function box(box, input, shown) {
        const gone = box.querySelector("[data-gone]");
        let last = null;
        let working = Promise.resolve(true);

        async function show(src) {
            if (src) {
                await draw(box.querySelector("img"), src);
            }
            box.hidden = !src;
            shown(Boolean(src));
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
        if (input.files.length) {
            working = take();
        } else {
            show(box.dataset.kept);
        }
    }

    window.javaboardChosenPhoto = { ready, put, address, draw, box };
})();
