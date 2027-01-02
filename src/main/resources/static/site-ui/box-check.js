"use strict";

// Tells what is wrong with a box on leaving it, not while typing: a toast says it and the box keeps the message until it
// is put right (shown while the cursor is in it, field-refusals.js). Boxes left empty or as the server filled them are not told, and the server checks everything again when
// the form is sent. Loaded after form-errors.js.
// - The rules of a box come with the page (fragments/form :: boxRules, AccountBoxRules): the first one that does not hold
//   is told, except that the parts still missing (letters, digits, …) are told together.
// - A one-line box with a least number of characters (fragments/form :: minLength, a post's title) tells when it is too
//   short. A long text is told on sending only (form-errors.js).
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
                error.dataset.followsTyping = ""; // It is put right below as the box is (field-refusals.js).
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

    function toast(error, box) {
        // The toast is read out, so the message is not read a second time.
        error.removeAttribute("role");
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => {
            if (error.isConnected) {
                window.javaboardToast(error.textContent, box);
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

    /** Tells what is wrong with the box each time it is left. */
    function tellOnLeaving(box, problem) {
        const watched = watch(box, problem);
        onLeaving(box, () => {
            const error = watched.tell();
            if (error) {
                toast(error, box);
            }
        });
        box.addEventListener("input", watched.typed);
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
        tellOnLeaving(box, () => {
            const value = box.autocomplete === "new-password" ? box.value : box.value.trim();
            return value === "" || box.value === box.defaultValue ? null : brokenRule(rules, value);
        });
    }

    for (const rule of document.querySelectorAll("[data-min-length-for]")) {
        const box = document.querySelector(rule.dataset.minLengthFor);
        if (box?.matches("input")) {
            tellOnLeaving(box, () => {
                const count = window.javaboardFormErrors.visibleCount(box.value);
                return count === 0 || box.value === box.defaultValue || count >= Number(rule.dataset.minLength)
                    ? null : rule.dataset.tooShort;
            });
        }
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
                    toast(error, again);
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
