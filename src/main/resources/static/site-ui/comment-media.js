"use strict";

// A new comment's photo or video link (fragments/board :: commentMediaInput): the camera button picks a picture (a copied
// one can also be pasted into the text box), the video button opens the address box and "넣기" takes the address. One of
// them at a time: what was chosen shows below with "✕" to take it out, and the other button waits until then. A large
// photo is made smaller first. A comment with either is sent from here, a photo with how far it is; refused, it says why
// with everything still in its place. The server checks everything again (CommentForm).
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

/** What each comment form with these buttons has to send, and how it is locked meanwhile. */
const commentMedia = new WeakMap();

function startCommentMedia(box) {
    const form = box.closest("form");
    const text = form.querySelector("textarea");
    const send = form.querySelector("button[type=submit]");
    const sendLabel = send.textContent;
    const photoButton = box.querySelector(".comment-media-photo");
    const videoButton = box.querySelector(".comment-media-video");
    const file = box.querySelector(".comment-media-file");
    const urlBox = box.querySelector(".comment-media-url");
    const url = urlBox?.querySelector("input");
    const chosen = box.querySelector(".comment-media-chosen");
    const thumb = chosen.querySelector(".comment-media-thumb");
    const name = chosen.querySelector(".comment-media-name");
    // Not told (a site's older copy of the form): the server says.
    const maxBytes = Number(box.dataset.maxBytes) || Infinity;
    // The photo taken, and the wait until it can be sent.
    let photo = null;
    let ready = Promise.resolve();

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
            window.javaboardToast?.("유튜브(쇼츠 포함), 틱톡, 인스타그램 릴스 동영상 주소를 넣어 주세요.", url);
            url.focus();
            return;
        }
        closeUrlBox();
        show(`▶ ${label}`, false);
    };
    box.querySelector(".comment-media-add")?.addEventListener("click", addVideo);
    url?.addEventListener("keydown", (event) => {
        if (event.key === "Enter") {
            event.preventDefault();
            addVideo();
        }
    });

    chosen.querySelector(".comment-media-clear").addEventListener("click", () => {
        empty();
        (photoButton ?? videoButton).focus();
    });

    const chip = chosen.firstElementChild;

    /** Nothing can be changed or sent again while the comment is on its way. */
    function lock(sending) {
        send.disabled = sending;
        send.textContent = sending ? "올리는 중…" : sendLabel;
        text.readOnly = sending;
        box.inert = sending;
    }

    async function answerTo(comment) {
        if (!photo) {
            return sendInPlace(form, comment);
        }
        const answer = await window.javaboardUpload(form.action, comment, chip, { Accept: "application/json" }, "사진");
        return inPlaceAnswer(answer.text);
    }

    commentMedia.set(form, {
        /** Whether a photo or an address goes with the comment. */
        chosen: () => photo !== null || Boolean(url?.value.trim()),
        /**
         * Sends the comment. Gives the server's answer, {address} or {error}; {} when it was not sent, which has been said
         * by then; null when the answer is a page (signed out, the check, an error).
         */
        async send() {
            const withPhoto = photo !== null;
            lock(true);
            try {
                await ready;
                // Nothing goes without its photo when that turned out not to fit (takePhoto).
                return withPhoto && !photo ? {} : await answerTo(new FormData(form));
            } catch {
                window.javaboardToast?.("사진을 올리지 못했습니다. 연결을 확인하고 다시 시도하세요.", chip);
                return {};
            } finally {
                lock(false);
            }
        },
        refused(why) {
            window.javaboardFormErrors.reveal(window.javaboardFormErrors.show(text, why), text);
        },
        /** Nothing of a comment that is sent is left to lose (comments.js) or to be sent once more on the way back. */
        empty() {
            text.value = "";
            text.dispatchEvent(new Event("input"));
            empty();
        }
    });
}

// On the document, so the form's own checks (form-errors.js) and the question about another comment being written
// (comments.js) come first and a submit they held back is left alone.
const sentPlainly = new WeakSet();
document.addEventListener("submit", async event => {
    const form = event.target;
    const media = commentMedia.get(form);
    if (event.defaultPrevented || !media?.chosen() || sentPlainly.delete(form)) {
        return;
    }
    event.preventDefault();
    const answer = await media.send();
    if (!answer) {
        // The browser sends the form itself and shows the page that comes back.
        sentPlainly.add(form);
        form.requestSubmit();
    } else if (answer.address) {
        media.empty();
        location.assign(answer.address);
    } else {
        if (answer.error) {
            media.refused(answer.error);
        }
        form.dispatchEvent(new CustomEvent("javaboard:unsent", { bubbles: true }));
    }
});

/** Starts the buttons in {@code part} of the page, e.g. a reply form made when "답글" is pressed (site-ui/board.js). */
window.javaboardCommentMedia = part => part.querySelectorAll("[data-comment-media]").forEach(startCommentMedia);
window.javaboardCommentMedia(document);
