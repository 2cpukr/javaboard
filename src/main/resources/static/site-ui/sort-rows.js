"use strict";

// A list whose rows are put in order by dragging (ol[data-sort], rows with data-id): by the row's handle (.pc-grip), or on it
// with the arrow keys. The row's form (.pc-order) says where it goes (to=BEFORE, before=<the row after it>) and is sent without
// loading the page; "맨 위로" moves the row the same way. Works on rows that came into the page later (swap-parts.js). Rows
// not shown yet (hidden) keep their place: the last one shown is put in front of them.
(() => {
    /** How near the window's edge the page scrolls along. */
    const SCROLL_EDGE = 70;
    let saving = Promise.resolve();

    function save(row, message) {
        const form = row.querySelector(".pc-order");
        const body = new FormData(form);
        const next = row.nextElementSibling;
        body.set("to", "BEFORE");
        if (next) {
            body.set("before", next.dataset.id);
        }
        saving = saving.then(async () => {
            const response = await fetch(form.action, {
                method: "POST", body, credentials: "same-origin", headers: { Accept: "application/json" }
            }).catch(() => null);
            if (response?.status === 204) {
                window.javaboardToast?.(message);
            } else {
                // What the server has is shown again.
                window.javaboardToastNext?.("순서를 바꾸지 못했습니다. 다시 해 주세요.");
                location.reload();
            }
        });
    }

    const place = row => `${[...row.parentElement.children].indexOf(row) + 1}번째로 옮겼습니다.`;

    document.addEventListener("keydown", event => {
        const grip = event.target.closest?.("[data-sort] .pc-grip");
        const up = event.key === "ArrowUp";
        if (!grip || !up && event.key !== "ArrowDown") {
            return;
        }
        event.preventDefault();
        const row = grip.closest("[data-id]");
        const other = up ? row.previousElementSibling : row.nextElementSibling;
        if (other && !other.hidden) {
            // The other row moves, so that the handle keeps the focus.
            row[up ? "after" : "before"](other);
            row.scrollIntoView({ block: "nearest" });
            save(row, place(row));
        }
    });

    document.addEventListener("submit", event => {
        const row = event.target.closest(".pc-order") && event.target.closest("[data-sort] > [data-id]");
        if (row && event.submitter?.value === "TOP") {
            event.preventDefault();
            row.parentElement.prepend(row);
            row.querySelector(".pc-grip").focus({ preventScroll: true });
            save(row, "맨 위로 옮겼습니다.");
        }
    });

    document.addEventListener("pointerdown", event => {
        const grip = event.target.closest("[data-sort] .pc-grip");
        if (grip && event.button === 0) {
            drag(grip, event);
        }
    });

    function drag(grip, start) {
        const row = grip.closest("[data-id]");
        const before = row.nextElementSibling;
        const held = start.clientY - row.getBoundingClientRect().top;
        const listening = new AbortController();
        let y = start.clientY;
        let dragging = true;

        const middle = other => {
            const box = other.getBoundingClientRect();
            return box.top + box.height / 2;
        };

        /** The row stays where it is in the page and the others go past it: moved itself, it would lose the finger. */
        function follow() {
            const top = y - held;
            const bottom = top + row.offsetHeight;
            while (row.previousElementSibling && top < middle(row.previousElementSibling)) {
                row.after(row.previousElementSibling);
            }
            while (row.nextElementSibling && !row.nextElementSibling.hidden && bottom > middle(row.nextElementSibling)) {
                row.before(row.nextElementSibling);
            }
            row.style.transform = "";
            row.style.transform = `translateY(${top - row.getBoundingClientRect().top}px)`;
        }

        function scrollAlong() {
            if (!dragging) {
                return;
            }
            const by = y < SCROLL_EDGE ? y - SCROLL_EDGE : Math.max(0, y - (window.innerHeight - SCROLL_EDGE));
            if (by) {
                window.scrollBy(0, by / 4);
                follow();
            }
            requestAnimationFrame(scrollAlong);
        }

        function end(dropped) {
            dragging = false;
            listening.abort();
            row.classList.remove("pc-dragged");
            row.style.transform = "";
            if (!dropped) {
                before ? before.before(row) : row.parentElement.append(row);
            } else if (row.nextElementSibling !== before) {
                save(row, place(row));
            }
        }

        grip.setPointerCapture(start.pointerId);
        row.classList.add("pc-dragged");
        requestAnimationFrame(scrollAlong);
        const { signal } = listening;
        grip.addEventListener("pointermove", event => {
            y = event.clientY;
            follow();
        }, { signal });
        grip.addEventListener("pointerup", () => end(true), { signal });
        grip.addEventListener("pointercancel", () => end(false), { signal });
        window.addEventListener("keydown", event => event.key === "Escape" && end(false), { signal });
    }
})();
