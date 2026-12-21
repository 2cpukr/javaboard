"use strict";

// A byte count as people read it, shared by the post form's scripts (attachments.js, upload-progress.js).
// window.javaboardByteSize(bytes): the same text as the server's ByteSizes: "512B", "12.3KB", "4.5MB".
// window.javaboardByteSize(bytes, true): steady for a count that keeps changing (upload progress): whole kilobytes,
// one decimal from megabytes up, so the text does not jump: "340KB", "5.0MB".
window.javaboardByteSize = (() => {
    const UNITS = ["KB", "MB", "GB", "TB"];
    return (bytes, steady = false) => {
        if (bytes < 1024) {
            return bytes + "B";
        }
        let value = bytes;
        let unit = -1;
        while (value >= 1024 && unit < UNITS.length - 1) {
            value /= 1024;
            unit++;
        }
        if (steady) {
            return (unit === 0 ? String(Math.round(value)) : value.toFixed(1)) + UNITS[unit];
        }
        return value.toFixed(1).replace(/\.0$/, "") + UNITS[unit];
    };
})();
