"use strict";

// Draws a chosen or uploaded photo anew in the browser; what was chosen stays as it is.
// - javaboardTurnPhoto turns it by quarters, for the ones that lie on their side (a post's files, the web editor's
//   pictures), as a new file of the same type and name.
// - javaboardShrinkPhoto makes a large one small enough to send (a post's files, a comment's photo, the web editor's
//   pictures, a banner's or popup's picture).
(() => {
    const TYPES = ["image/png", "image/jpeg", "image/webp"];
    // No board shows a picture wider than this (BoardAttachments.MAX_IMAGE_WIDTH), so a shrunk one looks the same.
    const SHOWN_WIDTH = 2000;
    // Safari on iPhones draws nothing on a canvas of more pixels than this.
    const MAX_PIXELS = 16_000_000;
    // JPEG and WebP: the next one only when the photo came out larger than allowed.
    const QUALITIES = [0.92, 0.8, 0.65];

    const encode = (canvas, type, quality) => new Promise((resolve) => canvas.toBlob(resolve, type, quality));

    /**
     * The photo drawn as a new {@code type} file called {@code name}, at most {@code maxWidth} pixels wide and turned
     * clockwise by {@code quarters}; null when the browser cannot read or write it, or it stays over {@code maxBytes}
     * (0: any size).
     */
    async function redraw(file, type, name, { quarters = 0, maxWidth = Infinity, maxBytes = 0 }) {
        try {
            const bitmap = await createImageBitmap(file);
            const scale = Math.min(1, maxWidth / bitmap.width, Math.sqrt(MAX_PIXELS / (bitmap.width * bitmap.height)));
            const width = Math.floor(bitmap.width * scale);
            const height = Math.floor(bitmap.height * scale);
            const canvas = document.createElement("canvas");
            canvas.width = quarters % 2 ? height : width;
            canvas.height = quarters % 2 ? width : height;
            const context = canvas.getContext("2d");
            context.imageSmoothingQuality = "high";
            if (type === "image/jpeg") {
                // A JPEG has no see-through parts: they would turn black.
                context.fillStyle = "#fff";
                context.fillRect(0, 0, canvas.width, canvas.height);
            }
            context.translate(canvas.width / 2, canvas.height / 2);
            context.rotate(quarters * Math.PI / 2);
            context.drawImage(bitmap, -width / 2, -height / 2, width, height);
            bitmap.close();
            for (const quality of type === "image/png" ? [undefined] : QUALITIES) {
                const drawn = await encode(canvas, type, quality);
                // A browser that cannot write the type answers with a PNG.
                if (!drawn || drawn.type !== type) {
                    return null;
                }
                if (!maxBytes || drawn.size <= maxBytes) {
                    return new File([drawn], name, { type });
                }
            }
        } catch {
            // Not a picture this browser reads.
        }
        return null;
    }

    /** Whether a WebP or PNG moves (it says so at its start) and would stop when drawn anew. */
    async function moves(file) {
        const start = new TextDecoder("latin1").decode(await file.slice(0, 4096).arrayBuffer());
        return start.startsWith("VP8X", 12) && (start.charCodeAt(20) & 2) !== 0 || start.includes("acTL");
    }

    /** Whether a photo of this type can be turned (a turned GIF would stop moving). */
    window.javaboardCanTurnPhoto = (type) => TYPES.includes(type) && typeof createImageBitmap === "function";

    /**
     * The photo turned clockwise by {@code quarters} (1 to 3) as a new File of at most {@code maxBytes} (0: any size);
     * null when the browser cannot read or write it, or it stays too large.
     */
    window.javaboardTurnPhoto = async (file, quarters, maxBytes = 0) => window.javaboardCanTurnPhoto(file.type)
        ? redraw(file, file.type, file.name || "photo", { quarters, maxBytes }) : null;

    /**
     * A smaller copy of the photo to send, a JPEG of at most {@code maxBytes} and {@code maxWidth} pixels in width (left
     * out: it looks the same on the site's pages); null when it moves (GIF, animated WebP or PNG), or the browser cannot
     * read it or get it that small.
     */
    window.javaboardShrinkPhoto = async (file, maxBytes, maxWidth = SHOWN_WIDTH) =>
        window.javaboardCanTurnPhoto(file.type) && !await moves(file).catch(() => true)
            ? redraw(file, "image/jpeg", "photo.jpg", { maxWidth, maxBytes }) : null;
})();
