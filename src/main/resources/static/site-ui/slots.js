"use strict";

// Fills the AdSense units drawn by fragments/banner (named without "banner"/"ad" so filter lists skip it): loads Google's ad script once (pages that may show ads allow
// it in their Content-Security-Policy) and asks it to fill each unit. Does nothing on pages without units.
(() => {
    const units = document.querySelectorAll("ins.adsbygoogle[data-ad-client]:not([data-unit-ready])");
    if (!units.length) {
        return;
    }
    if (!document.querySelector("script[data-adsense-loader]")) {
        const loader = document.createElement("script");
        loader.async = true;
        loader.crossOrigin = "anonymous";
        loader.dataset.adsenseLoader = "";
        loader.src = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client="
            + encodeURIComponent(units[0].dataset.adClient);
        document.head.append(loader);
    }
    for (const unit of units) {
        unit.dataset.unitReady = "";
        (window.adsbygoogle = window.adsbygoogle || []).push({});
    }
})();
