"use strict";

// Tabs that show one section of a long admin screen at a time (site settings, policies, the board dialog). Loaded by
// the screens that need it. Without JavaScript the tabs stay hidden and every section shows.
// adminTabs.attach({ nav, sections, idOf, address }): nav holds the buttons ([data-tab], aria-pressed); idOf(section)
// is the tab a section belongs to. With address the chosen tab is kept as #tab-<id> (#tab-none for an empty id), so
// a reload after a save stays on it. Returns { show, current, keep, tab }.
window.adminTabs = {
    attach({ nav, sections, idOf, address = false }) {
        const tabs = [...nav.querySelectorAll("[data-tab]")];
        const shown = [...sections];
        let current = "";

        function show(id) {
            const chosen = tabs.find(tab => tab.dataset.tab === id) ?? tabs[0];
            current = chosen.dataset.tab;
            for (const tab of tabs) {
                tab.setAttribute("aria-pressed", String(tab === chosen));
            }
            for (const section of shown) {
                section.hidden = idOf(section) !== current;
            }
        }

        // Keeps the given tab for the next load (after a save the page reloads).
        function keep(id) {
            history.replaceState(history.state, "", "#tab-" + (id || "none"));
        }

        if (tabs.length > 0) {
            for (const tab of tabs) {
                tab.addEventListener("click", () => {
                    show(tab.dataset.tab);
                    if (address) {
                        keep(current);
                    }
                });
            }
            const wanted = address && window.location.hash.startsWith("#tab-") ? window.location.hash.slice(5) : null;
            show(wanted === "none" ? "" : wanted);
            // A box that was refused stands in another tab (field-errors.js).
            for (const section of shown) {
                section.addEventListener("field-wanted", () => {
                    show(idOf(section));
                    if (address) {
                        keep(current);
                    }
                });
            }
            nav.hidden = false;
        }
        return { show, keep, current: () => current, tab: id => tabs.find(tab => tab.dataset.tab === id) };
    }
};
