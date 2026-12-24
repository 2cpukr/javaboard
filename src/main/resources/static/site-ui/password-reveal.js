"use strict";

// Puts an eye button inside every password field so people can check what they typed (site setting
// login.password_reveal; the page loads this script only while it is on). Shared by the site and admin pages. Tab goes from
// field to field past the button, and pressing it leaves the cursor in the field. The field goes back to hidden when its form is sent or reset. A field marked data-no-reveal is left alone.
(() => {
    const SVG = "http://www.w3.org/2000/svg";
    const EYE = ["M2.036 12.322a1.012 1.012 0 0 1 0-.639C3.423 7.51 7.36 4.5 12 4.5c4.638 0 8.573 3.007 9.963 7.178.07.207.07.431 0 .639C20.577 16.49 16.64 19.5 12 19.5c-4.638 0-8.573-3.007-9.963-7.178Z",
        "M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z"];
    const EYE_OFF = ["M3.98 8.223A10.477 10.477 0 0 0 1.934 12C3.226 16.338 7.244 19.5 12 19.5c.993 0 1.953-.138 2.863-.395M6.228 6.228A10.451 10.451 0 0 1 12 4.5c4.756 0 8.773 3.162 10.065 7.498a10.522 10.522 0 0 1-4.293 5.774M6.228 6.228 3 3m3.228 3.228 3.65 3.65m7.894 7.894L21 21m-3.228-3.228-3.65-3.65m0 0a3 3 0 1 0-4.243-4.243m4.242 4.242L9.88 9.88"];

    function icon(paths) {
        const svg = document.createElementNS(SVG, "svg");
        svg.setAttribute("viewBox", "0 0 24 24");
        svg.setAttribute("fill", "none");
        svg.setAttribute("stroke", "currentColor");
        svg.setAttribute("stroke-width", "1.5");
        svg.setAttribute("aria-hidden", "true");
        svg.classList.add("h-5", "w-5");
        for (const d of paths) {
            const path = document.createElementNS(SVG, "path");
            path.setAttribute("stroke-linecap", "round");
            path.setAttribute("stroke-linejoin", "round");
            path.setAttribute("d", d);
            svg.append(path);
        }
        return svg;
    }

    function show(field, button, visible) {
        field.type = visible ? "text" : "password";
        button.setAttribute("aria-pressed", String(visible));
        button.setAttribute("aria-label", visible ? "비밀번호 숨기기" : "비밀번호 보기");
        button.title = button.getAttribute("aria-label");
        button.replaceChildren(icon(visible ? EYE_OFF : EYE));
    }

    function attach(field) {
        const wrapper = document.createElement("span");
        wrapper.className = "password-reveal relative block";
        // A top margin belongs outside, or the button would not line up with the box.
        for (const name of [...field.classList].filter(name => /^mt-/.test(name))) {
            field.classList.remove(name);
            wrapper.classList.add(name);
        }
        field.classList.add("pr-11");
        field.before(wrapper);
        wrapper.append(field);
        const button = document.createElement("button");
        button.type = "button";
        button.tabIndex = -1;
        button.className = "password-reveal-button absolute inset-y-0 right-0 flex w-11 items-center justify-center rounded-r-lg text-slate-400 hover:text-slate-700 focus:text-slate-700 focus:outline-none";
        if (field.id) {
            button.setAttribute("aria-controls", field.id);
        }
        show(field, button, false);
        button.addEventListener("mousedown", event => event.preventDefault());
        button.addEventListener("click", () => {
            show(field, button, field.type === "password");
            field.focus();
        });
        wrapper.append(button);
        const form = field.form;
        if (form) {
            form.addEventListener("submit", () => show(field, button, false));
            form.addEventListener("reset", () => show(field, button, false));
        }
    }

    document.querySelectorAll("input[type=password]:not([data-no-reveal])").forEach(attach);
})();
