"use strict";

// The profile part of the member edit dialog (admin/members.html #info-profile): on opening it shows the member's
// profile text, signature and nickname icon (only the parts they have); on saving it sends the edited texts and the
// icon removal (only what changed) to PUT /api/admin/members/{id}/profile. members.js calls load and save.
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

    function show(profile) {
        fields.bio.value = profile.bio;
        fields.signature.value = profile.signature;
        fields.removeIcon.checked = false;
        parts.bio.hidden = !profile.bio;
        parts.signature.hidden = !profile.signature;
        parts.icon.hidden = !profile.iconUrl;
        if (profile.iconUrl) {
            iconImage.src = profile.iconUrl;
        }
        hint.hidden = parts.bio.hidden && parts.signature.hidden;
        box.hidden = hint.hidden && parts.icon.hidden;
    }

    async function load(memberId) {
        loaded = null;
        box.hidden = true;
        try {
            const profile = await request(`${encodeURIComponent(memberId)}/profile`);
            loaded = { id: memberId, profile };
            show(profile);
        } catch {
            // Without the profile the dialog still edits the account; nothing here is sent.
        }
    }

    // Sends what the administrator changed, nothing when nothing did.
    async function save(memberId) {
        if (!loaded || loaded.id !== memberId) {
            return;
        }
        const json = {
            bio: fields.bio.value !== loaded.profile.bio ? fields.bio.value : null,
            signature: fields.signature.value !== loaded.profile.signature ? fields.signature.value : null,
            removeIcon: fields.removeIcon.checked,
            // As the dialog opened: refused (409) when another administrator changed a text this one changes too.
            bioBefore: loaded.profile.bio,
            signatureBefore: loaded.profile.signature
        };
        if (json.bio !== null || json.signature !== null || json.removeIcon) {
            await request(`${encodeURIComponent(memberId)}/profile`, { method: "PUT", json });
        }
    }

    return { load, save };
})();
