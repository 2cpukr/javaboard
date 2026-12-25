"use strict";

// Keeps a member signed in while they write a post (board/write.html). A sign-in ends after a while without a request
// (30 minutes), and a long review is typed without one. So the form asks for a small address (SignedInController) at
// most every five minutes, and only while something is typed: a page left open still signs out. Once the sign-in is over
// it asks no more; the post that then cannot be sent is kept (site-ui/post-keep.js).
(() => {
    const EVERY_MS = 5 * 60 * 1000;
    let next = Date.now() + EVERY_MS;

    document.querySelector("form[data-signed-in-url]")?.addEventListener("input", async event => {
        if (Date.now() < next) {
            return;
        }
        next = Date.now() + EVERY_MS;
        try {
            const answer = await fetch(event.currentTarget.dataset.signedInUrl, { headers: { Accept: "application/json" } });
            if (answer.status === 401) {
                next = Infinity;
            }
        } catch (error) {
            // No connection now: asked again five minutes later.
        }
    });
})();
