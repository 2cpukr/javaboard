// Google Analytics (GA4): the inline part of Google's snippet, kept in a file because pages allow no inline scripts.
// The site head loads Google's gtag.js and this file with the measurement ID in data-id (SiteAnalytics).
(function () {
    var script = document.currentScript;
    var id = script && script.dataset.id;
    if (!id) {
        return;
    }
    window.dataLayer = window.dataLayer || [];
    window.gtag = function () {
        window.dataLayer.push(arguments);
    };
    window.gtag('js', new Date());
    window.gtag('config', id);
})();
