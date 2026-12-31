"use strict";

// The limits among the setting rows ("1분 120" on a line; where data-limits is "told", also "1분 120 알림 없음") are edited row by row
// ([data-limits] in admin/setting-values.html, setting-rows :: limitRow); the hidden text box holds the lines as they are saved. A row left
// empty is no line, and lines of another form show in the text box as they are.
// adminRequestLimits.draw() draws the rows of every one anew from its text box; focus(box) puts the cursor in the first.
window.adminRequestLimits = (() => {
    const SILENT = " 알림 없음";
    const HELP = "알림을 켠 조건을 넘을 때만 관리자에게 알립니다. 막는 것과 스로틀링 기록은 모든 조건에 그대로입니다.";
    const template = document.querySelector("#limit-row");
    const locked = document.body.classList.contains("admin-read-only");

    const textOf = box => box.querySelector("textarea");
    const rowsOf = box => [...box.querySelectorAll(".limit-row")];

    function add(box, [length = "", unit = "분", max = "", alerts = true] = []) {
        const row = template.content.firstElementChild.cloneNode(true);
        row.querySelector(".limit-length").value = length;
        row.querySelector(".limit-unit").value = unit;
        row.querySelector(".limit-max").value = max;
        if (box.dataset.limits === "told") {
            row.querySelector(".limit-alerts").checked = alerts;
        } else {
            row.querySelector("label").remove();
        }
        box.querySelector(".limit-rows").append(row);
        return row;
    }

    function write(box) {
        textOf(box).value = rowsOf(box).map(row => {
            const length = row.querySelector(".limit-length").value.trim();
            const max = row.querySelector(".limit-max").value.replaceAll(",", "").trim();
            return length || max ? `${length}${row.querySelector(".limit-unit").value} ${max}`
                + (row.querySelector(".limit-alerts")?.checked === false ? SILENT : "") : "";
        }).filter(Boolean).join("\n");
    }

    /** Tells the form that the text box, which nobody typed in, holds something else. */
    function changed(box) {
        write(box);
        textOf(box).dispatchEvent(new Event("change", { bubbles: true }));
    }

    function drawOne(box) {
        const lines = textOf(box).value.split("\n").filter(line => line.trim())
            .map(line => /^(\d+)\s*(초|분|시간|일) (\d+)( 알림 없음)?$/.exec(line.trim()));
        const known = !lines.includes(null);
        textOf(box).hidden = known;
        box.querySelector(".limit-edit")?.remove();
        if (!known) {
            return;
        }
        const edit = document.createElement("div");
        edit.className = "limit-edit";
        const rows = document.createElement("div");
        rows.className = "limit-rows";
        edit.append(rows);
        box.append(edit);
        lines.forEach(([, length, unit, max, silent]) => add(box, [length, unit, max, !silent]));
        if (locked) {
            edit.querySelectorAll("input, select, button").forEach(one => { one.disabled = true; });
            return;
        }
        const more = document.createElement("button");
        more.type = "button";
        more.className = "limit-add";
        more.textContent = "+ 조건 더하기";
        edit.append(more);
    }

    for (const box of document.querySelectorAll("[data-limits]")) {
        box.addEventListener("input", ({ target }) => target !== textOf(box) && changed(box));
        box.addEventListener("click", ({ target }) => {
            if (target.closest(".limit-add")) {
                add(box).querySelector(".limit-length").focus();
                return;
            }
            const row = target.closest(".limit-remove")?.closest(".limit-row");
            if (row) {
                const next = row.nextElementSibling ?? row.previousElementSibling;
                row.remove();
                (next?.querySelector(".limit-remove") ?? box.querySelector(".limit-add")).focus();
                changed(box);
            }
        });
        if (box.dataset.limits === "told") {
            box.closest(".opt-row").querySelector(".setting-note").append(` ${HELP}`);
        }
    }

    function focus(box) {
        [...box.querySelectorAll(".limit-length, .limit-add, textarea:not([hidden])")][0]?.focus();
    }

    const draw = () => document.querySelectorAll("[data-limits]").forEach(drawOne);
    draw();
    return { draw, focus };
})();
