"use strict";

// The popup form's preview (admin/popup-edit.html): after each change the server draws the unsaved popup on a small
// site page (POST /api/admin/popups/draft, popup/draft.html), put on the real home page and moved by dragging
// (popup-place.js), shown here in a frame as wide as a phone or a PC and scaled to the box; 크게 보기 moves the panel
// into a dialog as large as the window. Nothing is saved until 이대로 저장. What cannot be drawn yet (a size being typed)
// keeps the last drawing and says why. popupPreview.start({...}) returns { close() }, which ends 크게 보기.
(() => {
    const SCREENS = { phone: { width: 390, height: 720 }, pc: { width: 1280, height: 800 },
        wide: { width: 1920, height: 1000 } };
    const WAIT_MS = 400;
    const ROOM_AROUND = 370; // The page's header, the rest of the panel and the bar with the buttons.
    const ROOM_AROUND_LARGE = 310;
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
        const place = document.querySelector("#popup-place");
        const large = document.querySelector("#popup-large");
        const enlarge = document.querySelector("#popup-enlarge");
        const beside = panel.parentElement;
        const actions = document.querySelector("#popup-actions");
        const { content, positionTop, offsetX } = form.elements;
        let size = SCREENS.phone;
        let timer = 0;
        let asked = 0;
        let last = null;

        const room = () => Math.max(LEAST_HEIGHT, window.innerHeight - (large.open ? ROOM_AROUND_LARGE : ROOM_AROUND));

        function fit(frame) {
            window.sitePage.fit(screen, frame, size, room());
        }

        function across() {
            const far = Number(offsetX.value);
            return far === 0 ? "가운데" : `가운데에서 ${far < 0 ? "왼쪽" : "오른쪽"} ${Math.abs(far)}px`;
        }

        function tell() {
            place.textContent = form.elements.type.value === "TOP_BAR" ? "맨 위"
                : positionTop.value === "" && offsetX.value === "" ? "가운데"
                : `위 ${positionTop.value === "" ? "가운데" : `${positionTop.value}px`} · ${across()}`;
        }

        // A phone always shows it in the middle, so the place is chosen on a PC's screen.
        function movable(frame) {
            if (size === SCREENS.phone) {
                return;
            }
            window.popupPlace.draggable(frame, {
                started() {
                    clearTimeout(timer);
                    asked++; // A drawing on its way would take the popup out of the hand.
                },
                moved(top, across) {
                    positionTop.value = top;
                    offsetX.value = across;
                    tell();
                },
                dropped: placed
            });
        }

        // The place is in the form without an event: whoever listens to the form hears of it, and it is drawn at once.
        function placed() {
            form.dispatchEvent(new Event("change"));
            draw();
        }

        function show(html) {
            window.sitePage.show(screen, html, { size, room: room(), title: "팝업 미리보기 화면", ready: movable });
        }

        async function draw() {
            clearTimeout(timer);
            const turn = ++asked;
            tell();
            const now = values();
            const id = form.dataset.id;
            try {
                const drawn = await request(id ? `draft?id=${encodeURIComponent(id)}` : "draft", {
                    method: "POST",
                    html: true,
                    json: {
                        ...now, name: now.name.trim() || "팝업", startsAt: null, endsAt: null, linkUrl: null,
                        hideDays: now.hideDays ?? 0
                    }
                });
                const html = await window.popupPlace.onHome(form.dataset.home, drawn);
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

        function look(name) {
            size = SCREENS[name];
            buttons.forEach(one => one.setAttribute("aria-pressed", String(one.dataset.screen === name)));
            screen.replaceChildren();
            fit();
            if (last) {
                show(last);
            }
        }

        for (const button of buttons) {
            button.addEventListener("click", () => look(button.dataset.screen));
        }

        document.querySelector("#popup-center").addEventListener("click", () => {
            positionTop.value = "";
            offsetX.value = "";
            placed();
        });

        // A frame moved in the page loads again, so the drawing is shown anew on both ways.
        function move(into, label) {
            into.append(panel);
            (large.open ? panel : beside.parentElement).after(actions);
            enlarge.textContent = label;
            buttons.find(button => button.dataset.screen === "wide").hidden = !large.open;
            look("pc");
        }
        enlarge.addEventListener("click", () => {
            if (large.open) {
                large.close();
            } else {
                large.showModal();
                move(large, "작게 보기");
                enlarge.focus();
            }
        });
        large.addEventListener("close", () => {
            move(beside, "크게 보기");
            enlarge.focus();
        });

        window.addEventListener("resize", () => fit(screen.lastElementChild));
        fit();
        draw();
        return { close: () => large.close() };
    }

    window.popupPreview = { start };
})();
