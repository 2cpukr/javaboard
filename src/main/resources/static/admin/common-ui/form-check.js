"use strict";

// Boxes left empty or filled in wrongly, found before a form is sent and told all at once (the server tells the empty ones
// and the rest one after the other). Each is marked until it is changed, until what was wrong with it is solved in another
// box, or until it is out of sight. A box out of sight is left alone: it belongs to a choice that was not made.
// adminFormCheck.start(form, problems) returns send(request): runs request() when every box is fine, else throws what
// adminApi.showErrors shows; the boxes the server refuses are marked too. problems(): what else is wrong, by the box's name.
// A box the server knows by another name says so in data-sends; when there is a hidden box of that name, that one holds
// what is sent (an uploaded picture's name).
(() => {
    const EMPTY = { file: "파일을 골라 주세요.", "select-one": "골라 주세요." };

    function start(form, problems = () => ({})) {
        let others = {};

        function wrong(box) {
            const { validity, min, max } = box;
            const sent = form.elements[box.dataset.sends] ?? box;
            return box.required && !validity.badInput && !sent.value.trim() ? EMPTY[box.type] ?? "적어 주세요."
                : box.type !== "number" || validity.valid ? null
                : validity.badInput ? "숫자로 적어 주세요."
                : validity.stepMismatch ? "소수점 없이 적어 주세요."
                : `${min}에서 ${max} 사이로 적어 주세요.`;
        }

        function mark(box, on) {
            box.classList.toggle("admin-invalid", on);
            if (on) {
                box.setAttribute("aria-invalid", "true");
            } else {
                box.removeAttribute("aria-invalid");
            }
        }

        function markOnly(names) {
            for (const box of form.elements) {
                mark(box, names.includes(box.name) || names.includes(box.dataset.sends));
            }
        }

        function changed({ target }) {
            const marked = [...form.querySelectorAll(".admin-invalid")];
            if (!marked.length) {
                return;
            }
            const still = problems();
            const done = marked.filter(box => box === target || !box.getClientRects().length || box.name in others && !(box.name in still));
            done.forEach(box => mark(box, false));
            if (done.length === marked.length) {
                form.querySelector("[role=alert]").hidden = true; // All it told of is done.
            }
        }

        form.addEventListener("input", changed);
        form.addEventListener("change", changed);
        form.addEventListener("reset", () => markOnly([])); // Opened again for another one.

        return async function send(request) {
            const found = {};
            for (const box of form.elements) {
                const problem = box.name && box.getClientRects().length ? wrong(box) : null;
                if (problem) {
                    found[box.name] = problem;
                }
            }
            others = problems();
            Object.assign(found, others);
            markOnly(Object.keys(found));
            if (Object.keys(found).length) {
                throw Object.assign(new Error("빠뜨렸거나 잘못 적은 칸이 있습니다."), { status: 400, fields: found });
            }
            try {
                return await request();
            } catch (error) {
                markOnly(Object.keys(error.fields ?? {}));
                throw error;
            }
        };
    }

    window.adminFormCheck = { start };
})();
