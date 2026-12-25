"use strict";

// The popup form's preview (admin/popup-edit.html): after each change the server draws the unsaved popup on a small
// site page (POST /api/admin/popups/draft, popup/draft.html), shown here in a frame as wide as a phone or a PC and
// scaled to the box. Nothing is saved until 이대로 저장. What cannot be drawn yet (a size being typed) keeps the last
// drawing and says why. The frame may run the site's own scripts but not open windows or leave the page.
(() => {
    const SCREENS = { phone: { width: 390, height: 720 }, pc: { width: 1280, height: 800 } };
    const WAIT_MS = 400;
    const ROOM_AROUND = 220;
    const LEAST_HEIGHT = 320;

    function start({ form, request, values, labels }) {
        const panel = document.querySelector("#popup-preview");
        if (!panel.offsetParent) {
            return; // An administrator who may only look: there is nothing to try out.
        }
        const screen = document.querySelector("#popup-preview-screen");
        const status = document.querySelector("#popup-preview-status");
        const hint = status.textContent;
        const buttons = [...panel.querySelectorAll("[data-screen]")];
        const { content, contentDoc } = form.elements;
        let size = SCREENS.phone;
        let timer = 0;
        let asked = 0;
        let last = null;

        function fit(frame) {
            const room = Math.max(LEAST_HEIGHT, window.innerHeight - ROOM_AROUND);
            const scale = Math.min(screen.parentElement.clientWidth - 32, room * size.width / size.height, size.width) / size.width;
            screen.style.width = `${size.width * scale}px`;
            screen.style.height = `${size.height * scale}px`;
            if (frame) {
                Object.assign(frame.style, { position: "absolute", top: "0", left: "0", border: "0",
                    width: `${size.width}px`, height: `${size.height}px`,
                    transform: `scale(${scale})`, transformOrigin: "0 0" });
            }
        }

        // The new drawing takes the old one's place once it is ready, so the box does not flicker while typing.
        function show(html) {
            const frame = document.createElement("iframe");
            frame.setAttribute("sandbox", "allow-scripts allow-same-origin");
            frame.title = "팝업 미리보기 화면";
            frame.tabIndex = -1;
            fit(frame);
            frame.style.visibility = "hidden";
            frame.addEventListener("load", () => {
                for (const older of [...screen.children].slice(0, [...screen.children].indexOf(frame))) {
                    older.remove();
                }
                frame.style.visibility = "";
            });
            frame.srcdoc = html;
            screen.append(frame);
        }

        async function draw() {
            const turn = ++asked;
            const now = values();
            const rich = now.contentFormat === "RICH";
            const id = form.dataset.id;
            try {
                const html = await request(id ? `draft?id=${encodeURIComponent(id)}` : "draft", {
                    method: "POST",
                    html: true,
                    json: {
                        ...now, name: now.name.trim() || "팝업", startsAt: null, endsAt: null, linkUrl: null,
                        sortOrder: 0, hideDays: now.hideDays ?? 0,
                        contentDoc: rich ? content.javaboardDoc?.() ?? contentDoc.value : null
                    }
                });
                if (turn === asked) {
                    status.textContent = hint;
                    last = html;
                    show(last);
                }
            } catch (error) {
                if (turn === asked) {
                    const [field, messages] = Object.entries(error.fields ?? {})[0] ?? [];
                    status.textContent = field ? `${labels[field] ?? field}: ${[messages].flat()[0]}`
                        : error.status ? error.message : window.adminApi.connectionError;
                }
            }
        }

        function later() {
            clearTimeout(timer);
            timer = setTimeout(draw, WAIT_MS);
        }

        form.addEventListener("input", later);
        form.addEventListener("change", later);
        // The editor tells of its changes on its hidden text box, which does not bubble.
        content.addEventListener("input", later);
        // The background's name is set once its upload is done, without an event.
        new MutationObserver(later).observe(document.querySelector("#background-preview"),
            { attributes: true, attributeFilter: ["src", "hidden"] });

        for (const button of buttons) {
            button.addEventListener("click", () => {
                size = SCREENS[button.dataset.screen];
                buttons.forEach(one => one.setAttribute("aria-pressed", String(one === button)));
                screen.replaceChildren();
                fit();
                if (last) {
                    show(last);
                }
            });
        }
        window.addEventListener("resize", () => fit(screen.lastElementChild));
        fit();
        draw();
    }

    window.popupPreview = { start };
})();
