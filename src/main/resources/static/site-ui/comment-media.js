"use strict";

// A new comment's photo or video link (fragments/board :: commentMediaInput): the camera button picks a picture, the
// video button opens the address box and "넣기" takes the address. One of them at a time: what was chosen shows below
// with "✕" to take it out, and the other button waits until then. The server checks everything again (CommentForm).
const videoSites = [
    [/^(?:www\.|m\.)?youtube\.com$/, (url) => /^\/shorts\//.test(url.pathname) ? "유튜브 쇼츠" : "유튜브 동영상",
        (url) => /^\/(?:shorts|live|embed)\/[\w-]{11}\/?$/.test(url.pathname) || (url.pathname === "/watch" && /^[\w-]{11}$/.test(url.searchParams.get("v") ?? ""))],
    [/^youtu\.be$/, () => "유튜브 동영상", (url) => /^\/[\w-]{11}\/?$/.test(url.pathname)],
    [/^(?:www\.|m\.)?tiktok\.com$/, () => "틱톡 동영상", (url) => /^\/@[\w.]{0,40}\/video\/\d+\/?$/.test(url.pathname) || /^\/t\/[A-Za-z0-9]{5,20}\/?$/.test(url.pathname)],
    // What TikTok's phone app shares: the server finds the video behind it (TiktokShortLinks).
    [/^v[mt]\.tiktok\.com$/, () => "틱톡 동영상", (url) => /^\/[A-Za-z0-9]{5,20}\/?$/.test(url.pathname)],
    [/^(?:www\.)?instagram\.com$/, () => "인스타그램 릴스", (url) => /^\/(?:[\w.]{1,40}\/)?(?:reels?|p)\/[\w-]{5,40}\/?$/.test(url.pathname)]
];

/** What the address is ("유튜브 동영상", …), or null when it is not one of the sites' videos. */
function videoName(address) {
    let url;
    try {
        url = new URL(address.trim());
    } catch {
        return null;
    }
    if (url.protocol !== "https:" && url.protocol !== "http:") {
        return null;
    }
    const site = videoSites.find(([host, , matches]) => host.test(url.hostname.toLowerCase()) && matches(url));
    return site ? site[1](url) : null;
}

function startCommentMedia(box) {
    const photoButton = box.querySelector(".comment-media-photo");
    const videoButton = box.querySelector(".comment-media-video");
    const file = box.querySelector(".comment-media-file");
    const urlBox = box.querySelector(".comment-media-url");
    const url = urlBox?.querySelector("input");
    const chosen = box.querySelector(".comment-media-chosen");
    const thumb = chosen.querySelector(".comment-media-thumb");
    const name = chosen.querySelector(".comment-media-name");

    const show = async (label, picture) => {
        name.textContent = label;
        const preview = picture ? await window.javaboardPictureThumbnail(picture, 64) : null;
        if (preview) {
            thumb.src = preview;
        } else {
            thumb.removeAttribute("src");
        }
        thumb.hidden = !preview;
        chosen.hidden = !label;
        if (photoButton) {
            photoButton.disabled = Boolean(label);
        }
        if (videoButton) {
            videoButton.disabled = Boolean(label);
        }
    };

    photoButton?.addEventListener("click", () => file.click());
    file?.addEventListener("change", () => {
        const picture = file.files[0];
        if (picture) {
            if (urlBox) {
                urlBox.hidden = true;
                url.value = "";
                videoButton.setAttribute("aria-expanded", "false");
            }
            show("사진 1장", picture);
        }
    });

    videoButton?.addEventListener("click", () => {
        urlBox.hidden = !urlBox.hidden;
        videoButton.setAttribute("aria-expanded", String(!urlBox.hidden));
        if (!urlBox.hidden) {
            url.focus();
        }
    });
    const addVideo = () => {
        const label = videoName(url.value);
        if (!label) {
            window.javaboardToast?.("유튜브(쇼츠 포함), 틱톡, 인스타그램 릴스 동영상 주소를 넣어 주세요.", url);
            url.focus();
            return;
        }
        urlBox.hidden = true;
        videoButton.setAttribute("aria-expanded", "false");
        show(`▶ ${label}`, null);
    };
    box.querySelector(".comment-media-add")?.addEventListener("click", addVideo);
    url?.addEventListener("keydown", (event) => {
        if (event.key === "Enter") {
            event.preventDefault();
            addVideo();
        }
    });

    chosen.querySelector(".comment-media-clear").addEventListener("click", () => {
        if (file) {
            file.value = "";
        }
        if (url) {
            url.value = "";
        }
        show("", null);
        (photoButton ?? videoButton).focus();
    });
}

/** Starts the buttons in {@code part} of the page, e.g. a reply form made when "답글" is pressed (site-ui/board.js). */
window.javaboardCommentMedia = part => part.querySelectorAll("[data-comment-media]").forEach(startCommentMedia);
window.javaboardCommentMedia(document);
