"use strict";

// "더보기" under an audit row: the list leaves out the User-Agent and details; they are read when the row is opened and
// shown in the row below it, across the columns from 작업 구분 to 실행 일시, so the row itself keeps its width.
const table = document.querySelector("#audit-log-table");
if (table) {
    const details = window.adminApi.client(table.dataset.api);
    table.querySelectorAll(".audit-more").forEach(more => {
        const row = more.closest("tr").nextElementSibling;
        const list = row.querySelector(".audit-more-lines");
        const summary = more.querySelector("summary");
        let loaded = false;
        more.addEventListener("toggle", async () => {
            row.classList.toggle("hidden", !more.open);
            summary.textContent = more.open ? "접기" : "더보기";
            if (!more.open || loaded) {
                return;
            }
            loaded = true;
            try {
                const lines = await details(`${more.dataset.id}/details`);
                list.replaceChildren(...lines.flatMap(line => {
                    const label = document.createElement("dt");
                    label.className = "font-semibold text-slate-500";
                    label.textContent = line.label;
                    const value = document.createElement("dd");
                    // Codes and addresses are written like code, names of records like the rest.
                    value.className = `break-all text-slate-700${/^[\x20-\x7e]*$/.test(line.value) ? " font-mono" : ""}`;
                    value.textContent = line.value;
                    return [label, value];
                }));
            } catch (error) {
                loaded = false;
                list.textContent = "불러오지 못했습니다. 다시 펼쳐 보세요.";
            }
        });
    });
}
