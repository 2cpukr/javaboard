"use strict";

// The post form's files (fragments/attachment :: form).
// - "첨부 파일 n/최대" counts the kept files and the new ones.
// - Each new file gets a row: a small picture for images (drawn in the browser from the chosen file, so nothing is
//   sent or stored for it), name, size and [×] to take it out again. Choosing more adds to the earlier choice.
// - A new photo has [↻] to turn it by a quarter (site-ui/photo-turn.js), always from the chosen file.
// - A kept file's delete box becomes [×] / "되돌리기".
// - Files the board would refuse (too many, too big, another type, not an image) are left out at once with a notice
//   saying why, so they are never sent. The server checks everything again; images are recognized there by content.
// Pictures are data: URLs (the page's Content-Security-Policy allows data: images, not blob:).
const IMAGE_TYPES = ["image/png", "image/jpeg", "image/gif", "image/webp"];
const THUMB = 96;
/** The same text as the server's ByteSizes (site-ui/byte-size.js). */
const byteSize = (bytes) => window.javaboardByteSize(bytes);

/** A square picture of the image, or null (site-ui/picture-thumb.js). */
const thumbnail = (file) => window.javaboardPictureThumbnail(file, THUMB);

function extensionOf(name) {
    return name.includes(".") ? name.split(".").pop().toLowerCase() : "";
}

function placeholder(name) {
    const box = document.createElement("span");
    box.className = "attachment-thumb flex h-12 w-12 shrink-0 items-center justify-center overflow-hidden rounded-md bg-slate-100 text-xs font-semibold uppercase text-slate-500";
    box.setAttribute("aria-hidden", "true");
    box.textContent = extensionOf(name).slice(0, 4) || "파일";
    return box;
}

for (const box of document.querySelectorAll("fieldset.attachment-form")) {
    const input = box.querySelector("input[type=file]");
    const notice = box.querySelector(".attachment-notice");
    const count = box.querySelector(".attachment-count");
    const chosenList = box.querySelector(".attachment-chosen");
    const add = box.querySelector(".attachment-add");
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
        count.textContent = `${used()}/${maxCount}`;
        if (add) {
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
        const item = document.createElement("li");
        item.className = "attachment-new flex items-center gap-3 rounded-lg border border-indigo-100 bg-indigo-50/40 p-2";
        let picture = placeholder(file.name);
        item.append(picture);
        const draw = (shown) => thumbnail(shown).then((url) => {
            if (url) {
                const image = document.createElement("img");
                image.className = "attachment-thumb h-12 w-12 shrink-0 rounded-md object-cover ring-1 ring-slate-200";
                image.alt = "";
                image.width = 48;
                image.height = 48;
                image.src = url;
                picture.replaceWith(image);
                picture = image;
            }
        });
        draw(file);
        const name = document.createElement("span");
        name.className = "attachment-name min-w-0 flex-1 break-all text-slate-800";
        name.textContent = file.name;
        const size = document.createElement("span");
        size.className = "shrink-0 text-xs tabular-nums text-slate-500";
        size.textContent = byteSize(file.size);
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "attachment-remove min-h-11 min-w-11 shrink-0 rounded-lg text-[18px] text-slate-400 hover:bg-slate-100 hover:text-slate-700";
        remove.setAttribute("aria-label", `${file.name} 빼기`);
        remove.textContent = "×";
        let current = file;
        remove.addEventListener("click", () => {
            chosen = chosen.filter((other) => other !== current);
            item.remove();
            chosenList.hidden = chosen.length === 0;
            sync();
            showCount();
            (add || input).focus();
        });
        const tools = document.createElement("span");
        tools.className = "flex shrink-0 items-center";
        if (window.javaboardCanTurnPhoto?.(file.type)) {
            let quarters = 0;
            const turn = document.createElement("button");
            turn.type = "button";
            turn.className = "attachment-turn min-h-11 min-w-11 shrink-0 rounded-lg text-[18px] text-slate-500 hover:bg-slate-100 disabled:opacity-50";
            turn.title = "오른쪽으로 90도 돌리기";
            turn.setAttribute("aria-label", `${file.name} 오른쪽으로 90도 돌리기`);
            turn.textContent = "↻";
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
                size.textContent = byteSize(turned.size);
                sync();
                await draw(turned);
                turn.focus();
            });
            tools.append(turn);
        }
        tools.append(remove);
        item.append(name, size, tools);
        return item;
    }

    if (input) {
        input.addEventListener("change", () => {
            const messages = [];
            for (const file of input.files) {
                const reason = refusal(file);
                if (reason) {
                    messages.push(reason);
                } else if (used() >= maxCount) {
                    messages.push(`${file.name}: 파일은 ${maxCount}개까지 첨부할 수 있습니다.`);
                } else {
                    chosen.push(file);
                    chosenList.append(row(file));
                }
            }
            chosenList.hidden = chosen.length === 0;
            sync();
            showCount();
            tell(messages);
        });
        // The list shows what is chosen, so the input itself steps aside for the "파일 추가" button.
        // Only this class: with the full width kept, the hidden input would let the page scroll sideways.
        input.className = "sr-only";
        input.tabIndex = -1;
        input.setAttribute("aria-hidden", "true");
        add.hidden = false;
        add.addEventListener("click", () => input.click());
    }

    for (const removal of removals) {
        const item = removal.closest("li");
        const button = item.querySelector(".attachment-remove");
        const name = item.querySelector(".attachment-name").textContent;
        item.querySelector(".attachment-remove-box").hidden = true;
        button.hidden = false;
        button.addEventListener("click", () => {
            if (removal.checked && used() >= maxCount) {
                tell([`${name}: 파일은 ${maxCount}개까지 첨부할 수 있습니다. 다른 파일을 먼저 빼 주세요.`]);
                return;
            }
            removal.checked = !removal.checked;
            item.classList.toggle("opacity-50", removal.checked);
            item.querySelector(".attachment-name").classList.toggle("line-through", removal.checked);
            button.textContent = removal.checked ? "되돌리기" : "×";
            button.classList.toggle("text-[18px]", !removal.checked);
            button.classList.toggle("text-sm", removal.checked);
            button.classList.toggle("px-2", removal.checked);
            button.setAttribute("aria-label", removal.checked ? `${name} 삭제 취소` : `${name} 삭제`);
            showCount();
        });
    }
    showCount();
}
