"use strict";

// Tells at once when the second password box differs from the first (sign-up, a new password): on leaving either box,
// not while typing. The message goes as soon as the two are the same or the second is empty. The box names the first
// one (data-same-as, with its message in data-same-message, fragments/form :: passwordConfirm); the server checks again when the form is sent.
(() => {
    const REFUSED_LOOK = ["border-rose-400", "bg-rose-50"];
    const PLAIN_LOOK = ["border-slate-300", "bg-white"];

    function attach(field, again) {
        const errorId = `${again.id}-error`;
        const differs = () => again.value !== "" && again.value !== field.value;

        function look(refused) {
            again.classList.remove(...(refused ? PLAIN_LOOK : REFUSED_LOOK));
            again.classList.add(...(refused ? REFUSED_LOOK : PLAIN_LOOK));
            again.setAttribute("aria-invalid", String(refused));
        }

        function clear() {
            document.getElementById(errorId)?.remove();
            again.removeAttribute("aria-describedby");
            look(false);
        }

        function show() {
            clear();
            const error = document.createElement("p");
            error.id = errorId;
            error.className = "text-sm text-rose-700";
            error.setAttribute("role", "alert");
            error.textContent = again.dataset.sameMessage;
            again.closest(".form-field").append(error);
            again.setAttribute("aria-describedby", errorId);
            look(true);
        }

        for (const box of [field, again]) {
            box.addEventListener("blur", () => {
                if (differs()) {
                    show();
                }
            });
            box.addEventListener("input", () => {
                if (!differs() && document.getElementById(errorId)) {
                    clear();
                }
            });
        }
    }

    for (const again of document.querySelectorAll("input[data-same-as]")) {
        const field = document.getElementById(again.dataset.sameAs);
        if (field) {
            attach(field, again);
        }
    }
})();
