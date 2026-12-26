"use strict";

// The post form's files (fragments/attachment :: form).
// - The button counts the kept files and the new ones, "2/5", and keeps its place; the files follow it.
// - Each new file has a place in the list: a photo is a small square (drawn in the browser from the chosen file, so nothing
//   is sent or stored for it), another file a chip with its name and size. [×] takes it out again. Choosing more adds to
//   the earlier choice.
// - A new photo has [↻] to turn it by a quarter (site-ui/photo-turn.js), always from the chosen file.
// - A kept file's [×] ticks its delete box; it stays, faint, with [↶] to keep it after all.
// - Files the board would refuse (too many, too big, another type, not an image) are left out at once with a notice
//   saying why, so they are never sent. The server checks everything again; images are recognized there by content.
// Pictures are data: URLs (the page's Content-Security-Policy allows data: images, not blob:).
const IMAGE_TYPES = ["image/png", "image/jpeg", "image/gif", "image/webp"];
/** Three dots for each of the square's 60px, as a phone's screen has. */
const THUMB = 180;
/** The same text as the server's ByteSizes (site-ui/byte-size.js). */
const byteSize = (bytes) => window.javaboardByteSize(bytes);

/** A square picture of the image, or null (site-ui/picture-thumb.js). */
const thumbnail = (file) => window.javaboardPictureThumbnail(file, THUMB);

function extensionOf(name) {
    return name.includes(".") ? name.split(".").pop().toLowerCase() : "";
}

/** The name in its place, the ending apart: where a long one does not fit, it is cut before ".pdf" (post-form.css). */
function showName(place, name) {
    const ending = /.(\.[^.\s]{1,10})$/.exec(name)?.[1] ?? "";
    const start = document.createElement("span");
    start.textContent = name.slice(0, name.length - ending.length);
    place.replaceChildren(start, ending);
}

for (const box of document.querySelectorAll("fieldset.attachment-form")) {
    // Where the board takes no new files, only the kept ones are here: no input, button, notice or template.
    const input = box.querySelector("input[type=file]");
    const add = box.querySelector(".attachment-add");
    const count = box.querySelector(".attachment-count");
    const notice = box.querySelector(".attachment-notice");
    const blank = box.querySelector("template");
    const rows = box.querySelector(".attachment-rows");
    const rules = box.dataset;
    const maxCount = Number(rules.maxCount);
    const maxBytes = Number(rules.maxBytes);
    const imagesOnly = rules.imagesOnly === "true";
    const extensions = rules.extensions ? rules.extensions.split(",") : [];
    const removals = [...box.querySelectorAll("input[name=removeFiles]")];
    let chosen = [];

    function kept() {
        return removals.filter((removal) => !removal.checked).length;
    }

    function used() {
        return kept() + chosen.length;
    }

    function tell(messages) {
        if (!notice) {
            return;
        }
        if (messages.length > 0) {
            notice.textContent = messages.join(" ") + " 이 파일은 첨부하지 않았습니다.";
            notice.hidden = false;
            window.alert(messages.join("\n") + "\n\n이 파일은 첨부하지 않았습니다.");
        } else {
            notice.hidden = true;
        }
    }

    function refusal(file) {
        if (imagesOnly && !IMAGE_TYPES.includes(file.type)) {
            return `${file.name}: 이미지 파일(PNG, JPEG, GIF, WebP)만 첨부할 수 있습니다.`;
        }
        if (!imagesOnly && extensions.length > 0 && !extensions.includes(extensionOf(file.name))) {
            return `${file.name}: 첨부할 수 있는 파일 형식은 ${extensions.join(", ")}입니다.`;
        }
        if (file.size > maxBytes) {
            return `${file.name}: 파일은 ${rules.maxSize}까지 첨부할 수 있습니다.`;
        }
        return null;
    }

    function showCount() {
        if (add) {
            count.textContent = `${used()}/${maxCount}`;
            add.disabled = used() >= maxCount;
        }
    }

    /** The input sends exactly the files in the list. */
    function sync() {
        const files = new DataTransfer();
        chosen.forEach((file) => files.items.add(file));
        input.files = files.files;
    }

    function row(file) {
        const item = blank.content.firstElementChild.cloneNode(true);
        const photo = IMAGE_TYPES.includes(file.type);
        item.classList.add(photo ? "attachment-photo" : "attachment-paper");
        item.querySelector(photo ? ".attachment-sheet" : ".attachment-thumb").remove();
        showName(item.querySelector(".attachment-name"), file.name);
        const showSize = (bytes) => {
            item.querySelector("small").textContent = byteSize(bytes);
            item.title = `${file.name} (${byteSize(bytes)})`;
        };
        showSize(file.size);
        let picture = item.querySelector(".attachment-thumb");
        const draw = (shown) => thumbnail(shown).then((url) => {
            if (url) {
                const image = document.createElement("img");
                image.className = "attachment-thumb";
                image.alt = "";
                image.src = url;
                picture.replaceWith(image);
                picture = image;
            }
        });
        if (photo) {
            // The ending stands there while the picture is drawn, or when the browser cannot read it.
            picture.textContent = extensionOf(file.name).slice(0, 4);
            draw(file);
        }
        let current = file;
        const remove = item.querySelector(".attachment-remove");
        remove.setAttribute("aria-label", `${file.name} 빼기`);
        remove.addEventListener("click", () => {
            chosen = chosen.filter((other) => other !== current);
            item.remove();
            sync();
            showCount();
            add.focus();
        });
        const turn = item.querySelector(".attachment-turn");
        if (!window.javaboardCanTurnPhoto?.(file.type)) {
            turn.remove();
            return item;
        }
        let quarters = 0;
        turn.setAttribute("aria-label", `${file.name} 오른쪽으로 90도 돌리기`);
        turn.addEventListener("click", async () => {
            turn.disabled = true;
            const next = (quarters + 1) % 4;
            const turned = next === 0 ? file : await window.javaboardTurnPhoto(file, next, maxBytes);
            turn.disabled = false;
            const at = chosen.indexOf(current);
            if (at < 0) {
                return;
            }
            notice.hidden = turned !== null;
            if (!turned) {
                notice.textContent = `${file.name}: 사진을 돌리지 못했습니다.`;
                return;
            }
            quarters = next;
            current = turned;
            chosen[at] = turned;
            showSize(turned.size);
            sync();
            await draw(turned);
            turn.focus();
        });
        return item;
    }

    /** Adds what the input holds to the earlier choice. */
    function take() {
        const messages = [];
        for (const file of input.files) {
            const reason = refusal(file);
            if (reason) {
                messages.push(reason);
            } else if (used() >= maxCount) {
                messages.push(`${file.name}: 파일은 ${maxCount}개까지 첨부할 수 있습니다.`);
            } else {
                chosen.push(file);
                rows.append(row(file));
            }
        }
        sync();
        showCount();
        tell(messages);
    }

    for (const removal of removals) {
        const item = removal.closest("li");
        const button = item.querySelector(".attachment-remove");
        const name = item.querySelector(".attachment-name").textContent;
        showName(item.querySelector(".attachment-name"), name);
        const show = () => {
            item.classList.toggle("is-removed", removal.checked);
            button.title = removal.checked ? "되돌리기" : "빼기";
            button.setAttribute("aria-label", removal.checked ? `${name} 삭제 취소` : `${name} 삭제`);
        };
        button.addEventListener("click", () => {
            if (removal.checked && used() >= maxCount) {
                tell([`${name}: 파일은 ${maxCount}개까지 첨부할 수 있습니다. 다른 파일을 먼저 빼 주세요.`]);
                return;
            }
            removal.checked = !removal.checked;
            show();
            showCount();
        });
        // The browser may have kept the tick when the page is loaded again, and below what was chosen.
        show();
    }
    if (input) {
        add.addEventListener("click", () => input.click());
        input.addEventListener("change", take);
        take();
    }
}
