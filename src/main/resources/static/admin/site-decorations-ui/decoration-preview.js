"use strict";

// The decoration being made on the site's real page (common-ui/site-page.js), in place of any hanging there now, and placing
// those beside the content by dragging them on a PC's page. Nothing is saved here.
// decorationPreview.start(dialog, { pictures(), places, moved() }) returns { open(), draw() }: pictures() are the addresses
// { top, topPhone, left, right }, places the number boxes { left: { down, across }, right: … }, moved() is told once one was
// dragged; open() when the form is filled, draw() when what it says changed.
window.decorationPreview = (() => {
    const SCREENS = { pc: { width: 1280, height: 900 }, wide: { width: 1920, height: 1080 }, phone: { width: 390, height: 780 } };
    const ROOM_AROUND = 210;
    const LEAST_HEIGHT = 320;
    const SIDES = ["left", "right"];
    const DRAGS = "양옆 그림을 끌어 자리를 정합니다. 저장하기 전에는 사이트에 나오지 않습니다.";
    const ON_PHONES = "휴대폰에는 맨 위 그림만 나옵니다. 저장하기 전에는 사이트에 나오지 않습니다.";

    function start(dialog, { pictures, places, moved }) {
        const screen = dialog.querySelector("#decoration-screen");
        const status = dialog.querySelector("#decoration-preview-status");
        const itself = dialog.querySelector("#place-itself");
        const pages = [...dialog.querySelectorAll("button[data-address]")];
        const screens = [...dialog.querySelectorAll("button[data-screen]")];
        let address = pages[0].dataset.address;
        let device = "pc";
        let asked = 0;
        let shown = null; // The page in the frame.

        const room = () => Math.max(LEAST_HEIGHT, window.innerHeight - ROOM_AROUND);

        function press(buttons, chosen) {
            buttons.forEach(button => button.setAttribute("aria-pressed", String(button === chosen)));
        }

        async function load() {
            const mine = ++asked;
            const site = await window.sitePage.read(address, device === "phone" ? "phone" : "pc");
            if (mine !== asked || !dialog.open) {
                return;
            }
            if (!site) {
                shown = null;
                screen.replaceChildren();
                status.textContent = "사이트 화면을 불러오지 못해 미리보기를 보여 줄 수 없습니다.";
                return;
            }
            site.querySelectorAll(".top-picture, .side-pictures").forEach(one => one.remove());
            for (const part of site.body.children) {
                part.inert = true; // Only looked at: its links would open real pages in the frame.
            }
            site.documentElement.classList.add("overflow-hidden", "[scrollbar-gutter:auto]");
            window.sitePage.show(screen, window.sitePage.html(site), {
                size: SCREENS[device], room: room(), title: "명절 장식 미리보기",
                ready(frame) {
                    shown = frame.contentDocument;
                    draw();
                }
            });
        }

        function image(src) {
            const one = shown.createElement("img");
            one.src = src;
            one.alt = "";
            return one;
        }

        function draw() {
            if (!shown) {
                return;
            }
            shown.querySelectorAll(".top-picture, .side-pictures").forEach(one => one.remove());
            const { top, topPhone, ...sides } = pictures();
            const phone = device === "phone";
            if (top) {
                const box = shown.createElement("picture");
                box.className = "top-picture";
                box.classList.toggle("has-phone", Boolean(topPhone));
                box.append(image(phone && topPhone ? topPhone : top));
                window.siteDecoration.hang(box);
            }
            const beside = SIDES.filter(name => sides[name] && !phone);
            const line = shown.createElement("aside");
            line.className = "side-pictures";
            for (const name of beside) {
                const side = shown.createElement("span");
                side.className = `is-${name}`;
                side.append(image(sides[name]));
                window.siteDecoration.place(side, places[name].down.value, places[name].across.value);
                line.append(side);
                draggable(side, name);
            }
            const header = shown.getElementById("site-top") ?? shown.getElementById("site-header");
            header.after(line);
            itself.hidden = !beside.length;
            status.textContent = phone ? ON_PHONES : beside.length ? DRAGS : "저장하기 전에는 사이트에 나오지 않습니다.";
        }

        // The picture follows the pointer, as large as it was, no further out than the edge of the screen.
        function draggable(side, name) {
            const picture = side.firstElementChild;
            Object.assign(picture.style, { pointerEvents: "auto", cursor: "move", touchAction: "none", userSelect: "none",
                outline: "3px solid rgb(79 70 229)" });
            picture.addEventListener("dragstart", event => event.preventDefault());
            picture.addEventListener("pointerdown", event => {
                if (event.button !== 0) {
                    return;
                }
                event.preventDefault();
                picture.setPointerCapture(event.pointerId);
                const line = side.parentElement.getBoundingClientRect();
                const box = picture.getBoundingClientRect();
                const inner = name === "left" ? box.right : line.width - box.left; // From the screen's edge to the picture's inner one.
                const free = roomBeside(side.parentElement);
                const { down, across } = places[name];
                const move = step => {
                    const out = (step.clientX - event.clientX) * (name === "left" ? 1 : -1);
                    down.value = Math.round(Math.min(Math.max(0, box.top - line.top + step.clientY - event.clientY), Number(down.max)));
                    across.value = Math.round(Math.max(free - Math.max(inner + out, box.width), Number(across.min)));
                    window.siteDecoration.place(side, down.value, across.value);
                };
                const end = () => {
                    picture.removeEventListener("pointermove", move);
                    picture.removeEventListener("pointerup", end);
                    picture.removeEventListener("pointercancel", end);
                    moved();
                };
                picture.addEventListener("pointermove", move);
                picture.addEventListener("pointerup", end);
                picture.addEventListener("pointercancel", end);
            });
        }

        // How wide the style sheet says the free room beside the content is.
        function roomBeside(line) {
            const ruler = shown.createElement("i");
            Object.assign(ruler.style, { position: "absolute", width: "var(--room)" });
            line.append(ruler);
            const { width } = ruler.getBoundingClientRect();
            ruler.remove();
            return width;
        }

        pages.forEach(button => button.addEventListener("click", () => {
            ({ address } = button.dataset);
            press(pages, button);
            load();
        }));
        screens.forEach(button => button.addEventListener("click", () => {
            device = button.dataset.screen;
            press(screens, button);
            load();
        }));
        itself.addEventListener("click", () => {
            SIDES.forEach(name => Object.values(places[name]).forEach(box => { box.value = ""; }));
            draw();
            moved();
        });
        window.addEventListener("resize", () => {
            if (shown && dialog.open) {
                window.sitePage.fit(screen, screen.querySelector("iframe"), SCREENS[device], room());
            }
        });

        return {
            draw,
            open() {
                shown = null;
                screen.replaceChildren();
                window.sitePage.forget();
                setTimeout(load); // Once the dialog is open, as its width is measured.
            }
        };
    }

    return { start };
})();
