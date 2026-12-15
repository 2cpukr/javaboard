// After a member allowed or refused an AI app (templates/oauth/return.html): go back to the app at once.
(function () {
    "use strict";
    var link = document.getElementById("oauth-return");
    if (link && link.href) {
        window.location.replace(link.href);
    }
})();
