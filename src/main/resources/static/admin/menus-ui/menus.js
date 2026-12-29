"use strict";

// The admin menu screen (admin/menus.html). Its arrangement is locked until 배치 잠금 풀기, and again when the page is left:
// then menus and groups are dragged to their place or moved with ⋯, and each change is saved at once. The page never reloads: the board and the sidebar are taken anew from the server after a change.
(() => {
    const request = window.adminApi.client("../api/admin/menus");
    const page = window.adminApi.client(window.location.pathname);
    const board = document.querySelector("#menu-board");
    const search = document.querySelector("#menu-search");
    const screen = document.querySelector("#menu-screen");
    const lock = document.querySelector("#layout-lock");
    const chooser = document.querySelector("#menu-admin");
    const actions = document.querySelector("#menu-actions");
    const openName = window.adminGroups.nameDialog(request, async (message, dialog) => {
        dialog.close();
        await refresh();
        window.adminNotice.show(message);
    });
    let busy = false;

    // ---- Saving ----

    async function refresh() {
        try {
            const fresh = new DOMParser().parseFromString(await page("", { html: true }), "text/html");
            board.replaceChildren(...fresh.querySelector("#menu-board").childNodes);
            window.adminMenu.replace(fresh.querySelector("#admin-menu nav").childNodes);
            mark();
        } catch {
            window.adminNotice.reloadWith();
        }
    }

    // Sends a change, shows the result (or what went wrong) and puts the focus back on ⋯ (focus: a selector).
    async function save(send, message, focus) {
        busy = true;
        try {
            await send();
            await refresh();
            window.adminNotice.show(message);
        } catch (error) {
            window.adminNotice.failed(error);
            await refresh();
        } finally {
            busy = false;
        }
        if (focus) {
            board.querySelector(focus)?.focus({ preventScroll: true });
        }
    }

    const rowSelector = key => `.menu-row[data-key="${CSS.escape(key)}"]`;
    const cardSelector = id => `.menu-card[data-group-id="${CSS.escape(id)}"]`;

    // Puts the menu in a group card in front of a row (null = last), or hides it in the card of hidden menus.
    function moveMenu(row, card, before, focus) {
        const { key, label } = row.dataset;
        const from = row.closest(".menu-card");
        if ("hiddenMenus" in card.dataset) {
            return from === card ? null : hide(row, true, focus);
        }
        if (from === card && nextRow(row) === before) {
            return null;
        }
        return save(() => window.adminGroups.place(request, key, { groupId: Number(card.dataset.groupId), before: before?.dataset.key ?? null }),
            from === card ? `메뉴 '${label}'의 순서를 바꿨습니다.` : `메뉴 '${label}'을(를) '${card.dataset.groupName}'(으)로 옮겼습니다.`,
            focus && `${rowSelector(key)} .menu-more`);
    }

    function hide(row, hidden, focus) {
        const { key, label } = row.dataset;
        return save(() => request(`${encodeURIComponent(key)}/hidden`, { method: "PUT", json: { hidden } }),
            hidden ? `메뉴 '${label}'을(를) 왼쪽 메뉴에서 숨겼습니다.` : `메뉴 '${label}'을(를) 다시 보입니다.`,
            focus && `${rowSelector(key)} .menu-more`);
    }

    function moveGroup(card, position, focus) {
        const { groupId, groupName } = card.dataset;
        if (groupCards().indexOf(card) === position) {
            return null;
        }
        return save(() => request(`groups/${groupId}`, { method: "PATCH", json: { position } }),
            `그룹 '${groupName}'의 순서를 바꿨습니다.`, focus && `${cardSelector(groupId)} .menu-card-head .menu-more`);
    }

    const groupCards = () => [...board.querySelectorAll(".menu-card[data-group-id]")];
    const rowsIn = card => [...card.querySelectorAll(".menu-row")];
    const nextRow = row => rowsIn(row.closest(".menu-card")).at(rowsIn(row.closest(".menu-card")).indexOf(row) + 1) ?? null;

    // ---- The lock ----

    const unlocked = () => screen.dataset.mode === "arrange";

    // Arranging is for everyone's menu and permissions are one person's, so never both at once.
    async function unlock(button) {
        if (await window.menuPermissions.leave(button)) {
            screen.dataset.mode = "arrange";
            chooser.disabled = true;
        }
    }

    lock.addEventListener("click", () => {
        if (unlocked()) {
            screen.dataset.mode = "locked";
            chooser.disabled = false;
        } else {
            unlock(lock);
        }
    });

    board.addEventListener("click", async event => {
        const button = event.target.closest(".unlock-layout");
        if (button) {
            await unlock(button);
            board.querySelector(".menu-ungrouped .menu-more")?.focus({ preventScroll: true });
        }
    });

    // ---- Finding a menu ----

    function mark() {
        const word = search.value.trim().toLowerCase();
        for (const row of board.querySelectorAll(".menu-row")) {
            row.classList.toggle("menu-faded", !row.dataset.label.toLowerCase().includes(word));
        }
    }

    search.addEventListener("input", () => {
        mark();
        if (search.value.trim()) {
            board.querySelector(".menu-row:not(.menu-faded)")?.scrollIntoView({ block: "nearest" });
        }
    });

    // ---- ⋯ ----

    function action(label, run, { disabled = false, current = false } = {}) {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "block w-full rounded-md px-3 py-1.5 text-left hover:bg-indigo-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500 disabled:text-slate-400 disabled:hover:bg-transparent";
        button.classList.toggle("font-semibold", current);
        button.textContent = label;
        button.disabled = disabled;
        button.addEventListener("click", () => {
            actions.hidePopover();
            run();
        });
        return button;
    }

    function line() {
        const element = document.createElement("hr");
        element.className = "my-1 border-slate-200";
        return element;
    }

    function heading(text) {
        const element = document.createElement("p");
        element.className = "px-3 pb-1 pt-1.5 text-xs font-semibold text-slate-500";
        element.textContent = text;
        return element;
    }

    function menuActions(row) {
        const card = row.closest(".menu-card");
        const hidden = card !== null && "hiddenMenus" in card.dataset;
        const parts = [heading("옮길 그룹"), ...groupCards().map(group => action(
            group.dataset.groupName + (group === card ? " (지금)" : ""), () => moveMenu(row, group, null, true),
            { disabled: group === card, current: group === card }))];
        if (card && !hidden) {
            const rows = rowsIn(card);
            const at = rows.indexOf(row);
            const first = at === 0;
            const last = at === rows.length - 1;
            parts.push(line(), action("맨 위로", () => moveMenu(row, card, rows[0], true), { disabled: first }),
                action("위로", () => moveMenu(row, card, rows[at - 1], true), { disabled: first }),
                action("아래로", () => moveMenu(row, card, rows[at + 2] ?? null, true), { disabled: last }));
        }
        parts.push(line(), hidden ? action("다시 보이기", () => hide(row, false, true)) : action("숨기기", () => hide(row, true, true)));
        return parts;
    }

    function groupActions(card, button) {
        const at = groupCards().indexOf(card);
        const last = at === groupCards().length - 1;
        const group = { id: card.dataset.groupId, name: card.dataset.groupName };
        return [action("맨 앞으로", () => moveGroup(card, 0, true), { disabled: at === 0 }),
            action("앞으로", () => moveGroup(card, at - 1, true), { disabled: at === 0 }),
            action("뒤로", () => moveGroup(card, at + 1, true), { disabled: last }), line(),
            action("이름 변경", () => openName(group)),
            action("삭제", async () => {
                const message = await window.adminGroups.remove(request, button, group, "미분류");
                if (message) {
                    await refresh();
                    window.adminNotice.show(message);
                }
            })];
    }

    board.addEventListener("click", event => {
        const button = event.target.closest(".menu-more");
        if (!button || busy) {
            return;
        }
        const row = button.closest(".menu-row");
        actions.replaceChildren(...row ? menuActions(row) : groupActions(button.closest(".menu-card"), button));
        actions.showPopover();
        const at = button.getBoundingClientRect();
        actions.style.left = `${Math.max(8, at.right - actions.offsetWidth)}px`;
        actions.style.top = `${Math.max(8, Math.min(at.bottom + 4, window.innerHeight - actions.offsetHeight - 8))}px`;
        actions.querySelector("button:enabled").focus({ preventScroll: true });
    });

    document.querySelector("#new-group").addEventListener("click", () => openName(null));

    document.querySelector("#reset-menus").addEventListener("click", async event => {
        if (await window.askBox(event.currentTarget, "처음 설치했을 때의 배치로 되돌릴까요? 추가한 그룹은 없어지고, 숨긴 메뉴는 다시 보입니다.")) {
            await save(() => request("reset", { method: "POST" }), "메뉴를 처음 배치로 되돌렸습니다.");
        }
    });

    // ---- Dragging ----

    // How far the pointer moves before it is a drag, and how near the window's edge the page scrolls along.
    const DRAG_FROM = 5;
    const SCROLL_EDGE = 70;
    // The space under the line between groups (its mb-2).
    const LINE_GAP = 8;

    board.addEventListener("pointerdown", event => {
        const source = event.target.closest(".menu-row") ?? event.target.closest(".menu-card-head")?.closest(".menu-card");
        const byHandle = event.pointerType === "mouse" || event.target.closest(".drag-grip");
        if (!unlocked() || busy || event.button !== 0 || !source || !byHandle || event.target.closest("button")) {
            return;
        }
        drag(source, event);
    });

    function drag(source, start) {
        const menu = source.classList.contains("menu-row");
        const listening = new AbortController();
        const line = document.createElement(menu ? "li" : "div");
        line.className = `pointer-events-none h-1 rounded bg-indigo-600 ${menu ? "" : "mb-2"}`;
        let ghost = null;
        let x = start.clientX;
        let y = start.clientY;
        let drop = null;

        function begin() {
            const shown = menu ? source : source.querySelector(".menu-card-head");
            const box = shown.getBoundingClientRect();
            ghost = shown.cloneNode(true);
            ghost.querySelectorAll(".permission-only").forEach(part => part.remove());
            ghost.classList.add("pointer-events-none", "fixed", "z-50", "rounded-lg", "border", "border-indigo-500", "shadow-xl");
            ghost.setAttribute("aria-hidden", "true");
            ghost.style.width = `${box.width}px`;
            ghost.style.left = `${box.left - start.clientX}px`;
            ghost.style.top = `${box.top - start.clientY}px`;
            document.body.append(ghost);
            source.classList.add("opacity-30");
            requestAnimationFrame(scrollAlong);
        }

        function follow() {
            ghost.style.transform = `translate(${x}px, ${y}px)`;
            const card = document.elementFromPoint(x, y)?.closest("#menu-board .menu-card") ?? null;
            if (!card && onLine()) {
                return;
            }
            drop = card && (menu ? menuPlace(card) : groupPlace(card));
            if (!drop) {
                line.remove();
            }
        }

        // The line pushes the cards down as it appears: a pointer now on the line (or the gap under it) keeps its place.
        function onLine() {
            const box = line.getBoundingClientRect();
            return line.isConnected && x >= box.left && x <= box.right && y >= box.top && y <= box.bottom + LINE_GAP;
        }

        const lower = element => {
            const box = element.getBoundingClientRect();
            return y > box.top + box.height / 2;
        };

        // The row the menu would go in front of: the first one below the pointer.
        function menuPlace(card) {
            const before = rowsIn(card).find(row => !lower(row)) ?? null;
            const list = card.querySelector(".menu-list");
            list.insertBefore(line, before);
            return () => {
                // Dropped on its own place: the row after itself is where it already is.
                moveMenu(source, card, before === source ? nextRow(source) : before);
            };
        }

        function groupPlace(card) {
            if ("hiddenMenus" in card.dataset) {
                card.before(line);
                return () => moveGroup(source, groupCards().length - 1);
            }
            const after = lower(card);
            after ? card.after(line) : card.before(line);
            return () => {
                const others = groupCards().filter(other => other !== source);
                const at = others.indexOf(card);
                if (at >= 0) {
                    moveGroup(source, after ? at + 1 : at);
                }
            };
        }

        function scrollAlong() {
            if (!ghost) {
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
            listening.abort();
            if (!ghost) {
                return;
            }
            ghost.remove();
            ghost = null;
            line.remove();
            source.classList.remove("opacity-30");
            mark();
            if (dropped) {
                drop?.();
            }
        }

        const { signal } = listening;
        window.addEventListener("pointermove", event => {
            if (event.pointerId !== start.pointerId) {
                return;
            }
            x = event.clientX;
            y = event.clientY;
            if (!ghost && Math.hypot(x - start.clientX, y - start.clientY) >= DRAG_FROM) {
                begin();
            }
            if (ghost) {
                follow();
            }
        }, { signal });
        window.addEventListener("pointerup", event => event.pointerId === start.pointerId && end(true), { signal });
        window.addEventListener("pointercancel", event => event.pointerId === start.pointerId && end(false), { signal });
        window.addEventListener("keydown", event => event.key === "Escape" && end(false), { signal });
    }
})();
