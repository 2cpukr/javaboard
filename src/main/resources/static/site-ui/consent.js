"use strict";

// The required agreements on the sign-up forms (fragments/form :: policyConsent).

// "전체 동의": checking it checks every required agreement, and it follows them (checked only while all are). It has
// no name, so the server only sees the agreements themselves.
const agreeAll = document.querySelector("#agreeAll");
const agreements = [...document.querySelectorAll(".policy-consent .consent-item")];

// The ways to receive marketing information under the marketing consent (sign-up): ticking a way ticks the consent,
// and clearing the consent clears the ways. "전체 동의" ticks every way too.
const marketing = document.querySelector(".policy-consent #consent-marketing");
const channels = [...document.querySelectorAll(".policy-consent .marketing-channel")];

if (marketing && channels.length) {
    channels.forEach(channel => channel.addEventListener("change", () => {
        if (channel.checked && !marketing.checked) {
            marketing.checked = true;
            marketing.dispatchEvent(new Event("change"));
        }
    }));
    marketing.addEventListener("change", () => {
        if (!marketing.checked) {
            channels.forEach(channel => {
                channel.checked = false;
            });
        }
    });
}

if (agreeAll && agreements.length) {
    const follow = () => {
        agreeAll.checked = agreements.every(item => item.checked);
    };
    agreeAll.addEventListener("change", () => {
        agreements.forEach(item => {
            item.checked = agreeAll.checked;
        });
        channels.forEach(channel => {
            channel.checked = agreeAll.checked;
        });
    });
    agreements.forEach(item => item.addEventListener("change", follow));
    follow();
}

// "보기" opens the document in a popup on the page instead of leaving it (the link stays as a fallback). The popup
// closes with its buttons, Esc or a tap outside it, and the page behind does not scroll while it is open.
for (const link of document.querySelectorAll("a[data-policy-dialog]")) {
    const dialog = document.getElementById(link.dataset.policyDialog);
    if (!dialog) {
        continue;
    }
    link.addEventListener("click", event => {
        event.preventDefault();
        dialog.showModal();
        document.body.classList.add("overflow-hidden");
        dialog.querySelector(".overflow-y-auto").scrollTop = 0;
    });
    dialog.querySelectorAll("[data-close]").forEach(button => button.addEventListener("click", () => dialog.close()));
    dialog.addEventListener("click", event => {
        if (event.target === dialog) {
            dialog.close();
        }
    });
    dialog.addEventListener("close", () => {
        document.body.classList.remove("overflow-hidden");
        link.focus();
    });
}
