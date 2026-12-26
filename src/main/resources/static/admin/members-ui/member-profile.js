"use strict";

// The profile part of the member edit dialog (admin/members.html #info-profile): on opening it shows the member's
// profile text, signature and nickname icon (only the parts they have) and whether they may use icons; on saving it sends the edited texts and the
// icon removal or ban (only what changed) to PUT /api/admin/members/{id}/profile. members.js calls read, show and save.
window.memberProfile = (() => {
    const request = window.adminApi.client("../api/admin/members");
    const box = document.querySelector("#info-profile");
    const parts = {
        bio: box.querySelector("#info-bio"),
        signature: box.querySelector("#info-signature"),
        icon: box.querySelector("#info-icon")
    };
    const hint = box.querySelector("#info-profile-hint");
    const iconImage = box.querySelector("#info-icon-image");
    const fields = box.closest("form").elements;
    let loaded = null;

    /** The member's profile; null when it did not come: the dialog still edits the account, and nothing here is sent. */
    const read = memberId => request(`${encodeURIComponent(memberId)}/profile`).catch(() => null);

    function show(memberId, profile) {
        loaded = profile && { id: memberId, profile };
        box.hidden = true;
        if (!profile) {
            return;
        }
        fields.bio.value = profile.bio;
        fields.signature.value = profile.signature;
        fields.removeIcon.checked = false;
        fields.iconBanned.checked = profile.iconBanned;
        parts.bio.hidden = !profile.bio;
        parts.signature.hidden = !profile.signature;
        parts.icon.hidden = !profile.iconUrl;
        if (profile.iconUrl) {
            iconImage.src = profile.iconUrl;
        }
        hint.hidden = parts.bio.hidden && parts.signature.hidden;
        box.hidden = false;
    }

    // Sends what the administrator changed, nothing when nothing did; then the form shows what is stored.
    async function save(memberId) {
        if (!loaded || loaded.id !== memberId) {
            return;
        }
        const json = {
            bio: fields.bio.value !== loaded.profile.bio ? fields.bio.value : null,
            signature: fields.signature.value !== loaded.profile.signature ? fields.signature.value : null,
            removeIcon: fields.removeIcon.checked,
            iconBanned: fields.iconBanned.checked !== loaded.profile.iconBanned ? fields.iconBanned.checked : null,
            // As the dialog opened: refused (409) when another administrator changed a text this one changes too.
            bioBefore: loaded.profile.bio,
            signatureBefore: loaded.profile.signature
        };
        if (json.bio !== null || json.signature !== null || json.removeIcon || json.iconBanned !== null) {
            show(memberId, await request(`${encodeURIComponent(memberId)}/profile`, { method: "PUT", json }));
        }
    }

    return { read, show, save };
})();
