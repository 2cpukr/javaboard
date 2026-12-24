"use strict";

// The member login page (templates/login.html). On a PC the cursor waits in the first box to fill in. A refused sign-in
// opens the page again: the ID and the "로그인 유지" tick are put back, so only the password is typed again. They are kept
// in this tab (sessionStorage), never on the server or in the address, and only until the next page: here once they are
// back in the form, on any other page by common.js. The password is never kept. The tick also goes along on the links
// of the SNS buttons (KeepSignedIn).
(() => {
    const KEY = "javaboard-sign-in";
    const form = document.querySelector("#sign-in");
    if (!form) {
        return;
    }
    const { username, password, keep } = form.elements;

    try {
        const typed = JSON.parse(sessionStorage.getItem(KEY));
        sessionStorage.removeItem(KEY);
        if (typed) {
            username.value ||= typed.username;
            if (keep) {
                keep.checked = typed.keep;
            }
        }
    } catch {
        // Storage refused (private mode): the page starts empty.
    }
    form.addEventListener("submit", () => {
        try {
            sessionStorage.setItem(KEY, JSON.stringify({ username: username.value, keep: keep?.checked === true }));
        } catch {
            // As above.
        }
    });

    if (keep) {
        const social = [...document.querySelectorAll("a.social-button")].map(link => [link, link.getAttribute("href")]);
        const carry = () => {
            for (const [link, address] of social) {
                link.setAttribute("href", keep.checked ? `${address}?keep=true` : address);
            }
        };
        keep.addEventListener("change", carry);
        // Coming back to the page, the browser may have kept the tick.
        window.addEventListener("pageshow", carry);
        carry();
    }

    // Not on a touch screen: moving the cursor there opens the keyboard over the form.
    if (window.matchMedia("(hover: hover)").matches) {
        (username.value ? password : username).focus();
    }
})();
