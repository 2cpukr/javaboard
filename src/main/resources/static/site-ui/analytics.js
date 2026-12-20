// Google Analytics (GA4): the inline part of Google's snippet, kept in a file because pages allow no inline scripts.
// The site head loads Google's gtag.js and this file with the measurement ID in data-id (SiteAnalytics), on public
// pages only (AnalyticsPage). The address and the page it came from go without their query (after "?") or "#", so
// nothing a query carries (a search, a link's token) reaches Google.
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
    var bare = function (address) {
        return address ? address.split(/[?#]/)[0] : "";
    };
    // A post whose title the site keeps from analytics (settings analytics.public_titles / member_titles, secret posts)
    // sends its board's name (data-title) instead.
    window.gtag('config', id, {
        page_location: bare(location.href),
        page_referrer: bare(document.referrer),
        page_title: script.dataset.title || document.title
    });
})();
