// A page that only passes the browser on (templates/oauth/return.html back to an AI app, social/continue.html out to
// an SNS sign-in, admin/github-continue.html out to GitHub): follow its a[data-follow-link] at once. A form may only post to this site (CSP form-action, which
// also covers where its redirects end), so the way out is a link; the button stays for a browser without scripts.
(function () {
    "use strict";
    var link = document.querySelector("a[data-follow-link]");
    if (link && link.href) {
        window.location.replace(link.href);
    }
})();
