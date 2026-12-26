"use strict";

// 닉네임 아이콘 in 내 정보 (templates/my/info.html): the chosen picture shows at once, before it is saved, large in its place and as
// small as beside posts and comments. A picture this browser cannot read shows nothing; the server says what is wrong.
(() => {
    const box = document.getElementById("icon-file");
    const small = document.getElementById("icon-small");
    // Each place, the largest its picture is shown there, and what it showed when the page came.
    const places = [
        // In the row and in its form: one of the two is in sight, by the width of the page (my-page.css).
        ...[...document.querySelectorAll("#row-icon .my-face")].map(at => ({ at, width: 120, height: 60 })),
        { at: small, width: Number(small.dataset.width), height: Number(small.dataset.height) },
    ].map(place => ({ ...place, stored: [...place.at.childNodes] }));
    let chosen = 0;

    /** The picture fitted into the place, at twice its size for sharp screens. */
    const drawn = (picture, { width, height }) => {
        const scale = Math.min(width / picture.width, height / picture.height);
        const canvas = document.createElement("canvas");
        canvas.width = Math.max(1, Math.round(picture.width * scale * 2));
        canvas.height = Math.max(1, Math.round(picture.height * scale * 2));
        const pen = canvas.getContext("2d");
        pen.imageSmoothingQuality = "high";
        pen.drawImage(picture, 0, 0, canvas.width, canvas.height);
        const image = document.createElement("img");
        image.alt = "";
        image.className = "inline-block align-middle";
        image.src = canvas.toDataURL();
        image.style.width = `${canvas.width / 2}px`;
        image.style.height = `${canvas.height / 2}px`;
        return image;
    };

    const showStored = () => places.forEach(place => place.at.replaceChildren(...place.stored));

    box.addEventListener("change", async () => {
        const turn = ++chosen;
        const file = box.files[0];
        if (!file || !box.checkValidity()) {
            showStored();
            return;
        }
        try {
            const picture = await createImageBitmap(file);
            if (turn === chosen) {
                places.forEach(place => place.at.replaceChildren(drawn(picture, place)));
            }
            picture.close();
        } catch {
            if (turn === chosen) {
                showStored();
            }
        }
    });
    box.form.addEventListener("reset", () => {
        chosen++;
        showStored();
    });
})();
