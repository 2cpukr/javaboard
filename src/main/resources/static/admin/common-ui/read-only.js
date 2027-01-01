"use strict";

// Loaded by admin/layout.html only for an administrator who may look at the menu but not change it (READ without
// MANAGE). The buttons that start a change (data-manage) are already hidden by admin.css; this locks the page's own
// forms that save something (a form with no action; a filter form has one) so their values show but cannot be edited,
// and hides their submit buttons. The server refuses the change (403) either way.
for (const form of document.querySelectorAll("main form:not([action])")) {
    for (const element of form.elements) {
        if (element.matches(".opt-ask")) {
            // What a setting means may still be read: with its box locked, Tab stops at the mark itself.
            element.removeAttribute("tabindex");
            element.title = element.getAttribute("aria-label");
            continue;
        }
        if (element.type === "submit") {
            element.hidden = true;
        }
        element.disabled = true;
    }
}
