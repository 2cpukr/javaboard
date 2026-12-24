"use strict";

// Tells what is wrong with a box on leaving it, not while typing: a toast says it and a message stays at the box until it
// is put right. Boxes left empty or as the server filled them are not told, and the server checks everything again when
// the form is sent. Loaded after form-errors.js.
// - The rules of a box come with the page (fragments/form :: boxRules, AccountBoxRules): the first one that does not hold
//   is told, except that the parts still missing (letters, digits, …) are told together.
// - A second password box must repeat the first; the two are found by their ids, <name> and <name>Confirm.
(() => {
    const DIFFERENT = "비밀번호가 서로 다릅니다.";
    // The toast waits until the page has moved to the next box (a phone scrolls it above the keyboard).
    const TOAST_AFTER_MS = 300;

    let pressed = false;
    let afterPress = [];
    let toastTimer = 0;

    // A message under a box moves what is below it, so while a mouse button is down it waits: the press would miss.
    window.addEventListener("mousedown", () => {
        pressed = true;
    }, true);
    window.addEventListener("mouseup", () => {
        pressed = false;
        const waiting = afterPress;
        afterPress = [];
        // After the click, which follows at once.
        setTimeout(() => waiting.forEach(tell => tell()));
    }, true);

    function brokenRule(rules, value) {
        const broken = rules.filter(rule => !rule.pattern.test(value));
        const first = broken[0];
        if (!first?.missing) {
            return first?.message ?? null;
        }
        return first.message + broken.filter(rule => rule.missing).map(rule => rule.missing).join(", ");
    }

    /** Watches one box; problem() gives the message, or null. Returns what looks at the box again. */
    function watch(box, problem) {
        let error = null;

        function clear() {
            window.javaboardFormErrors.clear(box);
            error = null;
        }

        return {
            /** Shows the message, if there is one, and returns its element. */
            tell() {
                const message = problem();
                if (message === null) {
                    return null;
                }
                error = window.javaboardFormErrors.show(box, message);
                error.classList.add("form-field-side");
                return error;
            },
            /** Follows what is typed once the message shows. */
            typed() {
                const message = error && problem();
                if (message) {
                    error.textContent = message;
                } else if (error) {
                    clear();
                }
            },
            clear,
        };
    }

    function toast(error) {
        // The toast is read out, so the message is not read a second time.
        error.removeAttribute("role");
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => {
            if (error.isConnected) {
                window.javaboardToast(error.textContent, error);
            }
        }, TOAST_AFTER_MS);
    }

    function onLeaving(box, tell) {
        box.addEventListener("blur", event => {
            // Still in the box: another window came to the front.
            if (document.activeElement === box) {
                return;
            }
            const next = event.relatedTarget;
            if (pressed) {
                afterPress.push(() => tell(next));
            } else {
                tell(next);
            }
        });
    }

    const ruled = new Map();
    for (const rule of document.querySelectorAll("[data-box-rule-for]")) {
        const box = document.getElementById(rule.dataset.boxRuleFor);
        if (box) {
            const { pattern, message, missing } = rule.dataset;
            ruled.set(box, [...ruled.get(box) ?? [], { pattern: new RegExp(pattern, "u"), message, missing }]);
        }
    }
    for (const [box, rules] of ruled) {
        const watched = watch(box, () => {
            const value = box.autocomplete === "new-password" ? box.value : box.value.trim();
            return value === "" || box.value === box.defaultValue ? null : brokenRule(rules, value);
        });
        onLeaving(box, () => {
            const error = watched.tell();
            if (error) {
                toast(error);
            }
        });
        box.addEventListener("input", watched.typed);
    }

    for (const again of document.querySelectorAll("input[type=password][id$=Confirm]")) {
        const field = document.getElementById(again.id.replace(/Confirm$/, ""));
        if (!field) {
            continue;
        }
        const watched = watch(again, () => again.value !== "" && again.value !== field.value ? DIFFERENT : null);
        for (const box of [field, again]) {
            onLeaving(box, next => {
                const error = watched.tell();
                // Between the two the message is enough, and what is wrong with the first one itself is told first.
                if (error && next !== field && next !== again && (box === again || box.getAttribute("aria-invalid") !== "true")) {
                    toast(error);
                }
            });
            box.addEventListener("input", () => {
                watched.typed();
                if (again.value !== "" && again.value === field.value) {
                    watched.clear();
                }
            });
        }
    }
})();
