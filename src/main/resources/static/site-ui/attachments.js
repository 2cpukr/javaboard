"use strict";

// The post form's files (fragments/attachment :: form).
// - The button counts the kept files and the new ones, "2/5", and keeps its place; the files follow it.
// - Each new file has a place in the list: a photo is a small square (drawn in the browser from the chosen file, so nothing
//   is sent or stored for it), another file a chip with its name and size. [×] takes it out again. Choosing more adds to
//   the earlier choice.
// - A new photo has [↻] to turn it by a quarter (site-ui/photo-turn.js), always from the chosen file.
// - A photo over the board's size goes in as a smaller copy, made in the browser too. Its place in the list is there at
//   once, and the form waits for it (javaboardReady, which site-ui/upload-progress.js asks).
// - Files dropped anywhere on the page are taken as well, and a copied picture (a screen capture) pasted into the plain
//   text. A picture dropped on the web editor's text goes into the text.
// - A kept file's [×] ticks its delete box; it stays, faint, with [↶] to keep it after all.
// - Files the board would refuse (too many, too big, another type, not an image) are left out at once with a notice
//   saying why, so they are never sent. The server checks everything again; images are recognized there by content.
// Pictures are data: URLs (the page's Content-Security-Policy allows data: images, not blob:).
const IMAGE_TYPES = ["image/png", "image/jpeg", "image/gif", "image/webp"];
/** Three dots for each of the square's 60px, as a phone's screen has. */
const THUMB = 180;
/** As wide as the web editor leaves a large photo (src/main/editor/sending.js). */
const LARGE_WIDTH = 3000;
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

/** The name of a photo's smaller copy, which is a JPEG. */
const smallerName = (file) => file.type === "image/jpeg" ? file.name : `${file.name.replace(/\.[^.]*$/, "")}.jpg`;

/** Gives {@code take(files, refused)} what is dropped on the page or pasted into the form's plain text. */
function takeDropped(form, take) {
    // What is dragged from the page itself (its text, a small picture of the list) is no file of the writer's.
    let ofPage = false;
    document.addEventListener("dragstart", () => {
        ofPage = true;
    });
    document.addEventListener("dragend", () => {
        ofPage = false;
    });
    const isPicture = ({ type }) => IMAGE_TYPES.includes(type);
    const forEditor = ({ target, dataTransfer }) => target.parentElement?.closest(".rich-surface")
        && [...dataTransfer.items].every(isPicture);
    const isOurs = (event) => !ofPage && event.dataTransfer.types.includes("Files") && !forEditor(event);
    const mark = (over) => form.classList.toggle("is-dropping", over);

    document.addEventListener("dragover", (event) => {
        const ours = isOurs(event);
        mark(ours);
        if (ours) {
            event.preventDefault();
        }
    });
    document.addEventListener("dragleave", (event) => {
        // Out of the window.
        if (!event.relatedTarget) {
            mark(false);
        }
    });
    // Before the web editor, which would refuse a file that is no picture.
    document.addEventListener("drop", (event) => {
        const ours = isOurs(event);
        mark(false);
        // What was moved in the web editor is no longer there to say that its drag ended.
        ofPage = false;
        if (!ours) {
            return;
        }
        event.preventDefault();
        event.stopPropagation();
        const folders = [...event.dataTransfer.items].map((item) => item.webkitGetAsEntry?.())
            .filter((entry) => entry?.isDirectory).map(({ name }) => name);
        take([...event.dataTransfer.files].filter(({ name }) => !folders.includes(name)),
            folders.map((name) => `${name}: 폴더는 첨부할 수 없습니다.`));
    }, true);
    form.elements.content?.addEventListener("paste", (event) => {
        // Text copied with a picture of it, say from a spreadsheet, stays text.
        const files = [...event.clipboardData.files];
        if (files.length > 0 && !event.clipboardData.getData("text/plain")) {
            event.preventDefault();
            take(files);
        }
    });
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
    /** The large photos made smaller, one after the other: a phone would not hold several at once. */
    let shrinking = Promise.resolve();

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

    const takesName = (name) => imagesOnly || extensions.length === 0 || extensions.includes(extensionOf(name));
    const tooLarge = (file) => `${file.name}: 파일은 ${rules.maxSize}까지 첨부할 수 있습니다.`;

    function refusal(file) {
        if (imagesOnly && !IMAGE_TYPES.includes(file.type)) {
            return `${file.name}: 이미지 파일(PNG, JPEG, GIF, WebP)만 첨부할 수 있습니다.`;
        }
        if (!takesName(file.name)) {
            return `${file.name}: 첨부할 수 있는 파일 형식은 ${extensions.join(", ")}입니다.`;
        }
        const canShrink = window.javaboardCanTurnPhoto?.(file.type) && takesName(smallerName(file));
        return file.size > maxBytes && !canShrink ? tooLarge(file) : null;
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
        const describe = ({ name, size }) => {
            showName(item.querySelector(".attachment-name"), name);
            item.querySelector("small").textContent = byteSize(size);
            item.title = `${name} (${byteSize(size)})`;
        };
        describe(file);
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
        }
        let current = file;
        const isChosen = () => chosen.includes(current);
        /** Another version of the photo is sent in its place. */
        const change = (version) => {
            chosen[chosen.indexOf(current)] = version;
            current = version;
            describe(version);
            sync();
            return draw(version);
        };
        const takeOut = () => {
            chosen = chosen.filter((other) => other !== current);
            item.remove();
            sync();
            showCount();
        };
        const remove = item.querySelector(".attachment-remove");
        remove.setAttribute("aria-label", `${file.name} 빼기`);
        remove.addEventListener("click", () => {
            takeOut();
            add.focus();
        });
        const turn = item.querySelector(".attachment-turn");
        /** The photo it is turned from: as it was chosen, or its smaller copy. */
        let upright = file;
        const makeSmaller = async () => {
            const small = isChosen() ? await window.javaboardShrinkPhoto(file, maxBytes, LARGE_WIDTH) : null;
            if (!isChosen()) {
                return;
            }
            if (!small) {
                takeOut();
                tell([tooLarge(file)]);
                return;
            }
            upright = new File([small], smallerName(file), { type: small.type });
            turn.disabled = false;
            change(upright);
        };
        if (file.size > maxBytes) {
            turn.disabled = true;
            shrinking = shrinking.then(makeSmaller);
        } else if (photo) {
            draw(file);
        }
        if (!window.javaboardCanTurnPhoto?.(file.type)) {
            turn.remove();
            return item;
        }
        let quarters = 0;
        turn.setAttribute("aria-label", `${file.name} 오른쪽으로 90도 돌리기`);
        turn.addEventListener("click", async () => {
            turn.disabled = true;
            const next = (quarters + 1) % 4;
            const turned = next === 0 ? upright : await window.javaboardTurnPhoto(upright, next, maxBytes);
            turn.disabled = false;
            if (!isChosen()) {
                return;
            }
            notice.hidden = turned !== null;
            if (!turned) {
                notice.textContent = `${file.name}: 사진을 돌리지 못했습니다.`;
                return;
            }
            quarters = next;
            await change(turned);
            turn.focus();
        });
        return item;
    }

    /** Adds the files to the earlier choice; {@code refused} says of others why they are not among them. */
    function take(files, refused = []) {
        const messages = [...refused];
        for (const file of files) {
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
        input.addEventListener("change", () => take([...input.files]));
        // False when a photo turned out not to fit, or the choice was changed meanwhile: the writer looks again first.
        input.javaboardReady = async () => {
            const count = chosen.length;
            await shrinking;
            return chosen.length === count;
        };
        takeDropped(input.form, (files, refused) => {
            const before = used();
            take(files, refused);
            // Under a long text the list is out of sight.
            if (used() > before && add.getBoundingClientRect().top > window.innerHeight) {
                window.javaboardToast?.(`${add.querySelector("span").textContent}을 첨부했습니다(${used()}/${maxCount}).`);
            }
        });
        take([...input.files]);
    }
}
