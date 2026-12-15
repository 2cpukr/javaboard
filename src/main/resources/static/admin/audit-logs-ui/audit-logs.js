"use strict";

// "더보기" under an audit row: the list leaves out the User-Agent and details; they are read when the row is opened.
const table = document.querySelector("#audit-log-table");
if (table) {
    const details = window.adminApi.client(table.dataset.api);
    table.querySelectorAll(".audit-more").forEach(more => {
        let loaded = false;
        more.addEventListener("toggle", async () => {
            if (!more.open || loaded) {
                return;
            }
            loaded = true;
            const list = more.querySelector(".audit-more-lines");
            try {
                const lines = await details(`${more.dataset.id}/details`);
                list.replaceChildren(...lines.flatMap(line => {
                    const label = document.createElement("dt");
                    label.className = "font-semibold text-slate-500";
                    label.textContent = line.label;
                    const value = document.createElement("dd");
                    value.className = "mb-1 break-all font-mono text-slate-700";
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
