"use strict";

// The photos of the daily vote (templates/games/vote.html), one each.
// - The form's photo button shows what is chosen, or what the candidate being changed has; a press then takes it away.
// - An administrator's "사진 넣기" sends its photo once it is chosen (swap-parts.js).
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

    document.addEventListener("change", async event => {
        const form = event.target.closest(".vote-photo-put");
        const file = form && event.target.files?.[0];
        if (!file) {
            return;
        }
        const photo = await ready(file, Number(form.dataset.maxBytes));
        put(event.target, photo);
        if (photo && form.isConnected) {
            form.requestSubmit();
        }
    });

    const button = document.querySelector(".vote-photo-add");
    if (!button) {
        return;
    }
    const input = button.querySelector("input");
    const picture = button.querySelector("img");
    const gone = input.form.elements.photoGone;
    const name = input.ariaLabel;
    let working = Promise.resolve(true);

    function show(address) {
        picture.hidden = !address;
        button.classList.toggle("has-photo", !!address);
        input.ariaLabel = address ? "사진 빼기" : name;
        button.title = address ? "사진 빼기" : "사진 (선택)";
        if (address) {
            picture.src = address;
        }
    }

    async function take() {
        const file = input.files[0];
        if (!file) {
            show(null);
            return true;
        }
        const photo = await ready(file, Number(input.form.dataset.maxBytes));
        put(input, photo);
        // A photo this browser cannot draw is sent all the same, with an empty picture.
        show(photo && (await window.javaboardPictureThumbnail(photo, 80) ?? "data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw=="));
        return !!photo;
    }

    input.javaboardReady = () => working;
    input.addEventListener("change", () => {
        working = take();
    });
    // Also from the keyboard, which presses the input itself.
    input.addEventListener("click", event => {
        if (button.classList.contains("has-photo")) {
            event.preventDefault();
            put(input, null);
            if (gone && picture.dataset.kept) {
                gone.value = "true";
            }
            show(null);
        }
    });
    if (input.files.length) {
        working = take();
    } else {
        show(picture.dataset.kept);
    }
})();
