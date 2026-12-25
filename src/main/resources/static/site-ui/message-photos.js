"use strict";

// The message form's photos (messages/write.html, .message-photos).
// - "사진 첨부" stays the first thing in the row; what is chosen follows it, each with a small picture (drawn in the
//   browser, picture-thumb.js), its name, its size and [×]. Choosing again adds; once full, the button is off.
// - What the site would refuse (another type, too big, too many) is left out at once, with why under the row. The
//   server checks everything again and tells images by their content.
// The input sends exactly what the row shows. Without this script it stays on the page as the browser's own box.
(() => {
    const row = document.querySelector(".message-photos");
    if (!row) {
        return;
    }
    const input = row.querySelector("input[type=file]");
    const add = row.querySelector(".message-photo-add");
    const list = row.querySelector(".message-photo-list");
    const notice = row.querySelector(".message-photo-notice");
    const types = input.accept.split(",");
    const max = Number(row.dataset.max);
    let chosen = [];

    function sync() {
        const files = new DataTransfer();
        chosen.forEach(file => files.items.add(file));
        input.files = files.files;
        add.disabled = chosen.length >= max;
    }

    function refusal(file) {
        if (!types.includes(file.type)) {
            return `${file.name}: 사진(PNG, JPEG, GIF, WebP)만 붙일 수 있습니다.`;
        }
        if (file.size > Number(row.dataset.maxBytes)) {
            return `${file.name}: 사진은 한 장에 ${row.dataset.maxSize}까지 붙일 수 있습니다.`;
        }
        return chosen.length >= max ? `사진은 ${max}장까지 붙일 수 있습니다.` : null;
    }

    function show(file) {
        const item = row.querySelector("template").content.firstElementChild.cloneNode(true);
        const name = item.querySelector(".message-photo-name");
        name.textContent = file.name;
        name.title = file.name;
        item.querySelector("small").textContent = window.javaboardByteSize(file.size);
        const remove = item.querySelector("button");
        remove.setAttribute("aria-label", `${file.name} 빼기`);
        remove.addEventListener("click", () => {
            chosen = chosen.filter(other => other !== file);
            item.remove();
            notice.textContent = "";
            sync();
            add.focus();
        });
        list.append(item);
        window.javaboardPictureThumbnail(file, 48).then(url => {
            if (url) {
                item.querySelector("img").src = url;
            }
        });
    }

    function take() {
        const refused = new Set();
        for (const file of input.files) {
            const reason = refusal(file);
            if (reason) {
                refused.add(reason);
            } else {
                chosen.push(file);
                show(file);
            }
        }
        notice.textContent = [...refused].join(" ");
        document.getElementById("files-error")?.remove();
        sync();
    }

    input.hidden = true;
    add.hidden = false;
    add.addEventListener("click", () => input.click());
    input.addEventListener("change", take);
    // The browser may have kept what was chosen when the page is loaded again.
    take();
})();
