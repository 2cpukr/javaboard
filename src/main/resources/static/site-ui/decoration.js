"use strict";

// The holiday pictures (fragments/decoration.html, site-decoration.css). The one at the top goes into the header, whichever
// header the site has, so it lies between the header's background and its logo and links; it is out of sight until then.
// Those beside the content go where an administrator put them. The admin preview hangs its own with the same functions
// (admin/site-decorations-ui/decoration-preview.js).
window.siteDecoration = (() => {
    const hang = picture => picture.ownerDocument.getElementById("site-header")?.prepend(picture);

    // Down from the header and out from the content's edge, in pixels; without one of them it stands where there is room.
    function place(side, down, across) {
        side.style.setProperty("--down", `${Number(down) || 0}px`);
        const placed = across !== undefined && across !== "";
        side.classList.toggle("is-placed", placed);
        side.style.setProperty("--across", `${placed ? Number(across) : 0}px`);
    }

    return { hang, place };
})();
document.querySelectorAll(".top-picture").forEach(window.siteDecoration.hang);
document.querySelectorAll(".side-pictures > [data-down], .side-pictures > [data-across]")
    .forEach(side => window.siteDecoration.place(side, side.dataset.down, side.dataset.across));
