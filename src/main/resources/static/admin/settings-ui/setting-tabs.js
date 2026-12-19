"use strict";

// The settings screen's group tabs (admin/site-settings.html #setting-tabs): only the chosen group shows, the site icon
// with its own group. The choice is kept in the address (#tab-<group id>, #tab-none for 미분류) so the reload after a
// save stays on it. Without JavaScript the tabs stay hidden and every group shows.
window.settingTabs = (function () {
    const nav = document.querySelector("#setting-tabs");
    const tabs = [...nav.querySelectorAll(".setting-tab")];
    const sections = [...document.querySelectorAll(".setting-group")];
    const icon = document.querySelector("#site-icon");
    let current = "";

    function hashOf(groupId) {
        return "#tab-" + (groupId || "none");
    }

    function show(groupId) {
        const tab = tabs.find(candidate => candidate.dataset.tab === groupId) ?? tabs[0];
        current = tab.dataset.tab;
        for (const candidate of tabs) {
            candidate.setAttribute("aria-pressed", String(candidate === tab));
        }
        for (const section of sections) {
            section.hidden = section.dataset.groupId !== current;
        }
        icon.hidden = icon.dataset.group !== tab.dataset.name;
    }

    // Keeps the given group's tab for the next load (after a save the page reloads).
    function keep(groupId) {
        history.replaceState(null, "", hashOf(groupId));
    }

    if (tabs.length > 0) {
        for (const tab of tabs) {
            tab.addEventListener("click", () => {
                show(tab.dataset.tab);
                keep(current);
            });
        }
        const hash = window.location.hash.startsWith("#tab-") ? window.location.hash.slice(5) : null;
        show(hash === "none" ? "" : hash);
        nav.hidden = false;
    }

    return { current: () => current, keep };
})();
