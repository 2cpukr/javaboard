"use strict";

// A small picture of an image the member chose (a post's files, a comment's photo), drawn in the browser from the
// chosen file so nothing is sent or stored for it. A data: URL: the page's Content-Security-Policy allows data: images,
// not blob:.
(() => {
    const IMAGE_TYPES = ["image/png", "image/jpeg", "image/gif", "image/webp"];

    /** A square picture of the image (cut to the middle), {@code size} pixels wide; null when the browser cannot read it. */
    window.javaboardPictureThumbnail = async (file, size) => {
        if (!IMAGE_TYPES.includes(file.type) || typeof createImageBitmap !== "function") {
            return null;
        }
        try {
            const bitmap = await createImageBitmap(file);
            const side = Math.min(bitmap.width, bitmap.height);
            const canvas = document.createElement("canvas");
            canvas.width = size;
            canvas.height = size;
            canvas.getContext("2d").drawImage(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side,
                0, 0, size, size);
            bitmap.close();
            return canvas.toDataURL("image/jpeg", 0.8);
        } catch {
            return null;
        }
    };
})();
