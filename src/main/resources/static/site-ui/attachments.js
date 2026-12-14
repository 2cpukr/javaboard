"use strict";

// The post form's files (fragments/attachment :: form).
// - "첨부 파일 n/최대" counts the kept files and the new ones.
// - Each new file gets a row: a small picture for images (drawn in the browser from the chosen file, so nothing is
//   sent or stored for it), name, size and [×] to take it out again. Choosing more adds to the earlier choice.
// - A kept file's delete box becomes [×] / "되돌리기".
// - Files the board would refuse (too many, too big, another type, not an image) are left out at once with a notice
//   saying why, so they are never sent. The server checks everything again; images are recognized there by content.
// Pictures are data: URLs (the page's Content-Security-Policy allows data: images, not blob:).
const IMAGE_TYPES = ["image/png", "image/jpeg", "image/gif", "image/webp"];
const THUMB = 96;
const UNITS = ["KB", "MB", "GB", "TB"];

/** The same text as the server's ByteSizes: "512B", "12.3KB", "4.5MB". */
function byteSize(bytes) {
    if (bytes < 1024) {
        return bytes + "B";
    }
    let value = bytes;
    let unit = -1;
    while (value >= 1024 && unit < UNITS.length - 1) {
        value /= 1024;
        unit++;
    }
    return value.toFixed(1).replace(/\.0$/, "") + UNITS[unit];
}

/** A square picture of the image (cut to the middle), THUMB pixels wide; null when the browser cannot read it. */
async function thumbnail(file) {
    if (!IMAGE_TYPES.includes(file.type) || typeof createImageBitmap !== "function") {
        return null;
    }
    try {
        const bitmap = await createImageBitmap(file);
        const side = Math.min(bitmap.width, bitmap.height);
        const canvas = document.createElement("canvas");
        canvas.width = THUMB;
        canvas.height = THUMB;
        canvas.getContext("2d").drawImage(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side,
            0, 0, THUMB, THUMB);
        bitmap.close();
        return canvas.toDataURL("image/jpeg", 0.8);
    } catch {
        return null;
    }
}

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
        const picture = placeholder(file.name);
        item.append(picture);
        thumbnail(file).then((url) => {
            if (url) {
                const image = document.createElement("img");
                image.className = "attachment-thumb h-12 w-12 shrink-0 rounded-md object-cover ring-1 ring-slate-200";
                image.alt = "";
                image.width = 48;
                image.height = 48;
                image.src = url;
                picture.replaceWith(image);
            }
        });
        const name = document.createElement("span");
        name.className = "attachment-name min-w-0 flex-1 break-all text-slate-800";
        name.textContent = file.name;
        const size = document.createElement("span");
        size.className = "shrink-0 text-xs tabular-nums text-slate-500";
        size.textContent = byteSize(file.size);
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "attachment-remove min-h-11 min-w-11 shrink-0 rounded-lg text-lg text-slate-400 hover:bg-rose-50 hover:text-rose-600";
        remove.setAttribute("aria-label", `${file.name} 빼기`);
        remove.textContent = "×";
        remove.addEventListener("click", () => {
            chosen = chosen.filter((other) => other !== file);
            item.remove();
            chosenList.hidden = chosen.length === 0;
            sync();
            showCount();
            (add || input).focus();
        });
        item.append(name, size, remove);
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
        input.classList.add("sr-only");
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
            button.classList.toggle("text-lg", !removal.checked);
            button.classList.toggle("text-sm", removal.checked);
            button.classList.toggle("px-2", removal.checked);
            button.setAttribute("aria-label", removal.checked ? `${name} 삭제 취소` : `${name} 삭제`);
            showCount();
        });
    }
    showCount();
}
