"use strict";

// A new comment's photo or video link (fragments/board :: commentMediaInput): the camera button picks a picture (a copied
// one can also be pasted into the text box), the video button opens the address box and "넣기" takes the address. One of
// them at a time: what was chosen shows below with "✕" to take it out, and the other button waits until then. A large
// photo is made smaller first, and sent with how far it is (commentExtras of comment-send.js). The server checks
// everything again (CommentForm).
// While a comment is edited, the photo or video it has stands there with "✕", and the buttons come when there is none.
// The one in the comment fades until the change is sent (.is-leaving, site.css).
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

const PHOTO_TYPES = ["image/png", "image/jpeg", "image/gif", "image/webp"];
/** A photo up to this size goes as it is. */
const SMALL_PHOTO = 1024 * 1024;
const ONE_AT_A_TIME = "댓글 하나에 사진 1장 또는 링크 1개만 넣을 수 있습니다.";

/** The photo as it is sent: a large one made smaller (site-ui/photo-turn.js); null when it cannot be at most {@code maxBytes}. */
async function photoToSend(photo, maxBytes) {
    if (photo.size <= Math.min(SMALL_PHOTO, maxBytes)) {
        return photo;
    }
    const smaller = await window.javaboardShrinkPhoto(photo, maxBytes);
    const lighter = smaller && smaller.size < photo.size ? smaller : photo;
    return lighter.size <= maxBytes ? lighter : null;
}

function startCommentMedia(box) {
    const form = box.closest("form");
    const text = form.querySelector("textarea");
    const photoButton = box.querySelector(".comment-media-photo");
    const videoButton = box.querySelector(".comment-media-video");
    const file = box.querySelector(".comment-media-file");
    const urlBox = box.querySelector(".comment-media-url");
    const url = urlBox?.querySelector("input");
    const chosen = box.querySelector(".comment-media-chosen");
    const thumb = chosen.querySelector(".comment-media-thumb");
    const name = chosen.querySelector(".comment-media-name");
    const buttons = box.querySelector(".comment-media-buttons");
    const editing = form.action.endsWith("/edit");
    // Only in a comment that has a photo or video: "true" takes it off.
    const removal = box.querySelector(".comment-media-removal");
    // Not told (a site's older copy of the form): the server says.
    const maxBytes = Number(box.dataset.maxBytes) || Infinity;
    // The photo taken, and the wait until it can be sent.
    let photo = null;
    let ready = Promise.resolve();

    if (box.dataset.video) {
        name.textContent = `▶ ${videoName(box.dataset.video) ?? "동영상"}`;
    }
    const show = (label, picture) => {
        name.textContent = label;
        thumb.removeAttribute("src");
        // Its place is kept while the small picture is drawn.
        thumb.hidden = !picture;
        chosen.hidden = !label;
        for (const button of [photoButton, videoButton]) {
            if (button) {
                button.disabled = Boolean(label);
            }
        }
        if (editing) {
            buttons.hidden = Boolean(label);
            // Asked about before it is lost (comments.js).
            form.toggleAttribute("data-media-changed", Boolean(label) || removal?.value === "true");
        }
    };
    const closeUrlBox = () => {
        if (urlBox) {
            urlBox.hidden = true;
            videoButton.setAttribute("aria-expanded", "false");
        }
    };
    const empty = () => {
        photo = null;
        if (file) {
            file.value = "";
        }
        if (url) {
            url.value = "";
        }
        show("", false);
    };

    async function takePhoto(picture) {
        // The same words as the server's (ImageUploads).
        const refuse = why => {
            empty();
            window.javaboardToast?.(why, photoButton);
        };
        if (!PHOTO_TYPES.includes(picture.type)) {
            refuse("이미지 파일(PNG, JPEG, GIF, WebP)만 올릴 수 있습니다.");
            return;
        }
        if (url) {
            url.value = "";
        }
        closeUrlBox();
        photo = picture;
        show("사진 1장", true);
        const fitting = await photoToSend(picture, maxBytes);
        if (photo !== picture) {
            // Taken out meanwhile.
            return;
        }
        if (!fitting) {
            refuse(`이미지는 ${window.javaboardByteSize(maxBytes)}까지 올릴 수 있습니다.`);
            return;
        }
        if (file.files[0] !== fitting) {
            const files = new DataTransfer();
            files.items.add(fitting);
            file.files = files.files;
        }
        window.javaboardPictureThumbnail(fitting, 64).then(small => {
            if (photo !== picture) {
                return;
            }
            thumb.hidden = !small;
            if (small) {
                thumb.src = small;
            }
        });
    }

    photoButton?.addEventListener("click", () => file.click());
    file?.addEventListener("change", () => {
        if (file.files.length > 0) {
            ready = takePhoto(file.files[0]);
        }
    });
    if (photoButton) {
        // A copied picture (a screen capture). Text copied with a picture of it, say from a spreadsheet, stays text.
        text.addEventListener("paste", event => {
            const picture = [...event.clipboardData.files].find(({ type }) => type.startsWith("image/"));
            if (!picture || event.clipboardData.getData("text/plain")) {
                return;
            }
            event.preventDefault();
            if (chosen.hidden) {
                ready = takePhoto(picture);
            } else {
                window.javaboardToast?.(ONE_AT_A_TIME, chosen.firstElementChild);
            }
        });
    }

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
            window.javaboardFormErrors.show(url, "유튜브(쇼츠 포함), 틱톡, 인스타그램 릴스 동영상 주소를 넣어 주세요.");
            url.focus();
            return;
        }
        closeUrlBox();
        show(`▶ ${label}`, false);
    };
    box.querySelector(".comment-media-add")?.addEventListener("click", addVideo);
    url?.addEventListener("input", () => window.javaboardFormErrors.clear(url));
    url?.addEventListener("keydown", (event) => {
        if (event.key === "Enter") {
            event.preventDefault();
            addVideo();
        }
    });

    chosen.querySelector(".comment-media-clear").addEventListener("click", () => {
        if (removal) {
            removal.value = "true";
            form.closest(".comment").querySelector(".comment-photo, .comment-video")?.classList.add("is-leaving");
        }
        empty();
        // No button where the board takes no photos any more.
        (photoButton ?? videoButton ?? text).focus();
    });

    commentExtras.set(form, {
        async upload() {
            if (!photo) {
                return undefined;
            }
            await ready;
            // Nothing goes without its photo when that turned out not to fit (takePhoto).
            if (!photo) {
                return {};
            }
            const answer = await window.javaboardUpload(form.action, new FormData(form), chosen.firstElementChild,
                { Accept: "application/json" }, "사진");
            return inPlaceAnswer(answer.text);
        },
        empty
    });
}

/** Starts the buttons in {@code part} of the page, e.g. a reply form made when "답글" is pressed (site-ui/board.js). */
window.javaboardCommentMedia = part => part.querySelectorAll("[data-comment-media]").forEach(startCommentMedia);
window.javaboardCommentMedia(document);
