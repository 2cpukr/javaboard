"use strict";

// Turns a chosen or uploaded photo by quarters in the browser, for the ones that lie on their side (a post's files,
// the web editor's pictures). The turned photo is a new file of the same type and name; what was chosen stays as it is.
(() => {
    const TYPES = ["image/png", "image/jpeg", "image/webp"];
    // Safari on iPhones draws nothing on a canvas of more pixels than this.
    const MAX_PIXELS = 16_000_000;
    // JPEG and WebP: the next one only when the photo came out larger than allowed.
    const QUALITIES = [0.92, 0.8, 0.65];

    const encode = (canvas, type, quality) => new Promise((resolve) => canvas.toBlob(resolve, type, quality));

    /** Whether a photo of this type can be turned (a turned GIF would stop moving). */
    window.javaboardCanTurnPhoto = (type) => TYPES.includes(type) && typeof createImageBitmap === "function";

    /**
     * The photo turned clockwise by {@code quarters} (1 to 3) as a new File of at most {@code maxBytes} (0: any size);
     * null when the browser cannot read or write it, or it stays too large.
     */
    window.javaboardTurnPhoto = async (file, quarters, maxBytes = 0) => {
        if (!window.javaboardCanTurnPhoto(file.type)) {
            return null;
        }
        try {
            const bitmap = await createImageBitmap(file);
            const scale = Math.min(1, Math.sqrt(MAX_PIXELS / (bitmap.width * bitmap.height)));
            const width = Math.floor(bitmap.width * scale);
            const height = Math.floor(bitmap.height * scale);
            const canvas = document.createElement("canvas");
            canvas.width = quarters % 2 ? height : width;
            canvas.height = quarters % 2 ? width : height;
            const context = canvas.getContext("2d");
            context.translate(canvas.width / 2, canvas.height / 2);
            context.rotate(quarters * Math.PI / 2);
            context.drawImage(bitmap, -width / 2, -height / 2, width, height);
            bitmap.close();
            for (const quality of file.type === "image/png" ? [undefined] : QUALITIES) {
                const turned = await encode(canvas, file.type, quality);
                // A browser that cannot write the type answers with a PNG.
                if (!turned || turned.type !== file.type) {
                    return null;
                }
                if (!maxBytes || turned.size <= maxBytes) {
                    return new File([turned], file.name || "photo", { type: file.type });
                }
            }
        } catch {
            // Not a picture this browser reads.
        }
        return null;
    };
})();
