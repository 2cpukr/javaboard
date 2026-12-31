"use strict";

// The icon's row of 내 정보 (templates/my/info.html): the chosen picture shows at once in its place, before it is saved.
// A picture this browser cannot read shows nothing; the server says what is wrong. One larger than the server takes is
// refused here, and the row stays as it was (my-page.css shows 저장 only for a file that may be sent).
(() => {
    const box = document.getElementById("icon-file");
    const most = Number(box.dataset.maxBytes);
    const face = document.querySelector("#row-icon .my-face");
    const stored = [...face.childNodes];
    const width = 120, height = 40; // the largest it is shown (my-page.css)
    let chosen = 0;

    /** The picture fitted into its place, at twice its size for sharp screens. */
    const drawn = picture => {
        const scale = Math.min(width / picture.width, height / picture.height);
        const canvas = document.createElement("canvas");
        canvas.width = Math.max(1, Math.round(picture.width * scale * 2));
        canvas.height = Math.max(1, Math.round(picture.height * scale * 2));
        const pen = canvas.getContext("2d");
        pen.imageSmoothingQuality = "high";
        pen.drawImage(picture, 0, 0, canvas.width, canvas.height);
        const image = document.createElement("img");
        image.alt = "";
        image.src = canvas.toDataURL();
        image.style.width = `${canvas.width / 2}px`;
        image.style.height = `${canvas.height / 2}px`;
        return image;
    };

    const showStored = () => face.replaceChildren(...stored);

    box.addEventListener("change", async () => {
        const turn = ++chosen;
        const file = box.files[0];
        box.setCustomValidity(file?.size > most ? `그림 파일은 ${Math.floor(most / 1024 / 1024)}MB까지 올릴 수 있습니다.` : "");
        if (!file || !box.reportValidity()) {
            showStored();
            return;
        }
        document.getElementById("save-icon").focus();
        try {
            const picture = await createImageBitmap(file);
            if (turn === chosen) {
                face.replaceChildren(drawn(picture));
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
    // 변경 is out of sight until the form is reset.
    document.getElementById("cancel-icon").addEventListener("click", () => setTimeout(() => box.focus()));
})();
