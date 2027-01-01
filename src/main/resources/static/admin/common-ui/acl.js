"use strict";

// The permission dialog of a member resource (a board, a board group...), shared by the admin pages that own them.
// adminAcl.attach(".edit-acl") opens templates/admin/acl.html :: dialog for each button: data-type and data-key name
// the resource (GET/PUT /api/admin/acl/{type}/{key}), data-name titles the dialog, and data-parent-key and
// data-parent-name name the resource it follows while it has no rules of its own. A resource that follows its parent
// starts from the parent's permissions; saving a change makes them its own, and "같게 하기" removes its rules, as does
// saving exactly what the parent has. A group names the boards that change with it.
// Saving leaves the dialog open with what is stored then; the list is loaded again once it is closed.
// An administrator who may only look (data-read-only="true", or a read-only page) sees them without saving.
//
// Three parts: who looks after it (members with MANAGE, by nickname; they are given every permission, as MANAGE alone
// does not let them read), who may do the rest (one select per permission, "level n and above"; saving keeps one grant
// per permission at the lowest level chosen), and the member groups with a permission of their own (checkboxes). MANAGE
// is not offered by level: one that is there already is shown and can be taken away. Beside a select stands what the
// group says where it says something else, and under it what does not fit together (not refused, field-note.js).
// adminAcl.who(rows, permission) says who may, for other scripts of these pages (board-group-change.js).
(() => {
    const request = window.adminApi.client("../api/admin/acl");
    const asks = {
        LIST: "목록 보기", READ: "글 읽기", WRITE: "글쓰기", REPLY: "답글", COMMENT: "댓글", DELETE: "삭제", DOWNLOAD: "파일 내려받기"
    };
    const columns = {
        LIST: "목록", READ: "읽기", WRITE: "글쓰기", REPLY: "답글", COMMENT: "댓글", DELETE: "삭제", DOWNLOAD: "파일", MANAGE: "맡김"
    };
    // What the resource is called in the dialog; "대상" for a kind not listed.
    const kinds = {
        BOARD: { name: "게시판", about: "남의 글·댓글을 지우고, 공지를 올리고, 비밀글을 봅니다." },
        BOARD_GROUP: {
            name: "그룹", about: "이 그룹의 게시판(권한을 따로 정한 게시판은 빼고)에서 남의 글·댓글을 지우고, 공지를 올리고, 비밀글을 봅니다."
        }
    };
    const LEVEL = "LEVEL";
    const USER = "USER";
    const MANAGE = "MANAGE";

    const dialog = document.querySelector("#acl-dialog");
    if (!dialog) {
        return;
    }
    const part = id => dialog.querySelector(`#acl-${id}`);
    const errors = part("errors");
    const save = part("save");
    const inherit = part("inherit");
    let target = null;
    let matrix = null;
    let start = "";
    let readOnly = false;
    /** Who looks after the group but not after this board. */
    let leftOut = [];
    /** The box under each level select (field-note.js). */
    const notes = new Map();

    const keepers = window.adminAclKeepers({
        box: part("keeper-box"),
        find: nickname => request(`${path()}/member?nickname=${encodeURIComponent(nickname)}`),
        changed() {
            if (matrix) {
                describeParentKeepers();
                window.adminDialogs.tell(dialog);
            }
        }
    });

    const path = () => `${encodeURIComponent(target.type)}/${encodeURIComponent(target.key)}`;
    const kind = () => kinds[target.type]?.name ?? "대상";
    const manages = row => row.granted.includes(MANAGE);
    const names = rows => rows.map(row => row.label).join(", ");
    const NOBODY_ELSE = "맡은 사람만";

    /** The lowest level a permission is given to, or undefined. */
    const lowest = (rows, permission) => rows.find(row => row.subjectType === LEVEL && row.granted.includes(permission));

    function element(tag, text, className) {
        const made = document.createElement(tag);
        made.textContent = text;
        made.className = className;
        return made;
    }

    /** rows: what the resource has, or what it follows; the subjects without a permission come from its own table. */
    function render(rows) {
        const levels = matrix.rows.filter(row => row.subjectType === LEVEL);
        const members = rows.filter(row => row.subjectType === USER);
        part("keepers").hidden = !matrix.permissions.includes(MANAGE);
        keepers.fill(members.filter(manages), readOnly);
        notes.forEach(note => note.remove());
        notes.clear();
        part("levels").replaceChildren(...matrix.permissions.filter(permission => permission !== MANAGE)
            .map(permission => levelRow(permission, levels, lowest(rows, permission))));
        describeLevels();

        const managing = lowest(rows, MANAGE);
        part("level-manage").hidden = !managing;
        part("level-manage-box").checked = Boolean(managing);
        part("level-manage-box").value = managing?.subjectKey ?? "";
        part("level-manage-box").disabled = readOnly;
        part("level-manage-who").textContent = managing?.label ?? "";

        renderGroups([...matrix.rows.filter(row => row.subjectType !== LEVEL && row.subjectType !== USER)
            .map(row => ({ ...row, granted: rows.find(same(row))?.granted ?? [] })),
            ...members.filter(row => !manages(row))]);
    }

    const same = row => other => other.subjectType === row.subjectType && other.subjectKey === row.subjectKey;

    function levelRow(permission, levels, chosen) {
        const label = element("label", "", "flex items-center justify-between gap-3");
        const select = element("select", "", "acl-level w-52 shrink-0 rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm "
            + "focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500");
        select.dataset.permission = permission;
        for (const row of levels) {
            select.append(new Option(row.label, row.subjectKey));
        }
        select.append(new Option(NOBODY_ELSE, ""));
        select.value = chosen?.subjectKey ?? "";
        select.disabled = readOnly;
        select.addEventListener("change", describeLevels);
        notes.set(select, window.adminFieldNote(select));
        label.append(element("span", asks[permission] ?? permission, "text-sm text-slate-700"),
            element("span", "", "acl-parent-level ml-auto text-xs text-indigo-700"), select);
        return label;
    }

    /** What does not fit together, by the permission whose select says it; not refused. */
    function oddLevels(level) {
        const odd = new Map(["REPLY", "COMMENT", "DOWNLOAD"].filter(permission => level[permission] < level.READ)
            .map(permission => [permission, `"글 읽기"보다 넓습니다. 글을 못 읽는 사람은 "${asks[permission]}"도 쓸 수 없습니다.`]));
        if (odd.size) {
            odd.set("READ", `${[...odd.keys()].map(permission => `"${asks[permission]}"`).join(", ")} 권한이 "글 읽기"보다 넓습니다. 글을 못 읽는 사람은 쓸 수 없습니다.`);
        }
        if (level.LIST > level.READ) {
            odd.set("LIST", "\"목록 보기\"가 \"글 읽기\"보다 좁습니다. 글은 읽을 수 있는데 목록과 메뉴에 게시판이 안 보이는 사람이 생깁니다.");
        }
        return odd;
    }

    /** What the group says where a select says something else, and what does not fit; shown under the one just picked. */
    function describeLevels(event) {
        const selects = [...dialog.querySelectorAll(".acl-level")];
        const level = {};
        for (const select of selects) {
            const above = lowest(matrix.parentRows, select.dataset.permission);
            select.previousElementSibling.textContent = target.parentKey && matrix.parentRows.length
                && (above?.subjectKey ?? "") !== select.value ? `그룹은 ${above?.label ?? NOBODY_ELSE}` : "";
            level[select.dataset.permission] = select.value ? Number(select.value) : Infinity;
        }
        const odd = oddLevels(level);
        for (const select of selects) {
            const { permission } = select.dataset;
            const picked = select === event?.target;
            // The others are measured by 글 읽기: that one is only told about when it is the one picked.
            const told = permission === "READ" ? picked && [odd.get("READ"), odd.get("LIST")] : [odd.get(permission)];
            notes.get(select).say((told || []).filter(Boolean), { show: picked });
        }
    }

    function renderGroups(rows) {
        const groups = part("groups");
        groups.hidden = rows.length === 0;
        groups.open = rows.some(row => row.granted.length > 0);
        part("head").replaceChildren(element("th", "", "px-2 py-2"), ...matrix.permissions.map(permission =>
            element("th", columns[permission] ?? permission, "whitespace-nowrap px-2 py-2 text-center")));
        for (const th of part("head").children) {
            th.scope = "col";
        }
        part("body").replaceChildren(...rows.map(row => {
            const tr = document.createElement("tr");
            const name = element("th", row.label, "px-2 py-2 text-left font-medium text-slate-800");
            name.scope = "row";
            tr.append(name, ...matrix.permissions.map(permission => {
                const td = element("td", "", "px-2 py-2 text-center");
                const box = element("input", "", "acl-grant h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500");
                box.type = "checkbox";
                box.dataset.subjectType = row.subjectType;
                box.dataset.subjectKey = row.subjectKey;
                box.dataset.permission = permission;
                box.checked = row.granted.includes(permission);
                box.disabled = readOnly;
                box.setAttribute("aria-label", `${row.label} ${columns[permission] ?? permission}`);
                td.append(box);
                return td;
            }));
            return tr;
        }));
    }

    function grants() {
        const levels = [...dialog.querySelectorAll(".acl-level")].filter(select => select.value)
            .map(select => ({ subjectType: LEVEL, subjectKey: select.value, permission: select.dataset.permission }));
        const byLevel = part("level-manage-box");
        if (byLevel.checked && byLevel.value) {
            levels.push({ subjectType: LEVEL, subjectKey: byLevel.value, permission: MANAGE });
        }
        const members = keepers.rows().flatMap(row => matrix.permissions.map(permission =>
            ({ subjectType: USER, subjectKey: row.subjectKey, permission })));
        // Someone made to look after it may have had a row of their own in the table.
        const kept = new Set(members.map(grant => grant.subjectKey));
        const checked = [...dialog.querySelectorAll(".acl-grant:checked")].map(({ dataset }) => ({
            subjectType: dataset.subjectType, subjectKey: dataset.subjectKey, permission: dataset.permission
        })).filter(grant => grant.subjectType !== USER || !kept.has(grant.subjectKey));
        return [...levels, ...members, ...checked];
    }

    const stateOf = list => JSON.stringify(list.map(grant => `${grant.subjectType}|${grant.subjectKey}|${grant.permission}`).sort());

    function describe() {
        const parent = target.parentName;
        let text = `이 ${kind()}의 권한입니다.`;
        if (!matrix.inherited && target.parentKey) {
            text = `이 ${kind()}만 따로 정한 권한입니다. '${parent}' 그룹의 권한을 바꿔도 여기는 그대로입니다.`;
        } else if (!matrix.inherited && target.type === "BOARD_GROUP") {
            text = "이 그룹의 권한입니다.";
        } else if (matrix.inherited) {
            text = target.parentKey ? `지금은 '${parent}' 그룹과 같습니다. 바꾸면 이 ${kind()}만 달라집니다.`
                : "정한 권한이 없어 아무도 쓸 수 없습니다. 골라서 저장하세요.";
        }
        part("status").textContent = text;
        part("below").hidden = !matrix.following.length && !matrix.separate.length;
        part("below-following").textContent = matrix.following.length
            ? `저장하면 함께 바뀌는 게시판 ${matrix.following.length}개: ${matrix.following.join(", ")}` : "함께 바뀌는 게시판이 없습니다.";
        part("below-separate").textContent = matrix.separate.length
            ? `그대로인 게시판 ${matrix.separate.length}개(따로 정함): ${matrix.separate.join(", ")}` : "";
        part("keepers-title").textContent = `이 ${kind()}을 맡은 사람`;
        part("keepers-about").textContent = kinds[target.type]?.about ?? "";
        part("hidden").hidden = matrix.hiddenRules === 0;
        part("hidden").textContent = `화면에 보이지 않는 규칙 ${matrix.hiddenRules}개(거부 규칙, 다른 우선순위)는 저장해도 그대로 남습니다.`;
        inherit.hidden = readOnly || !target.parentKey || matrix.inherited;
        inherit.textContent = `'${parent}' 그룹과 같게 하기`;
    }

    // A resource with rules of its own does not look at its group's, so who looks after the group is not looking after it.
    function describeParentKeepers() {
        const chosen = new Set(keepers.rows().map(row => row.subjectKey));
        const ofParent = matrix.parentRows.filter(row => row.subjectType === USER && manages(row));
        const left = ofParent.filter(row => !chosen.has(row.subjectKey));
        const both = matrix.inherited ? ofParent.filter(row => chosen.has(row.subjectKey)) : [];
        const lines = [];
        if (both.length) {
            lines.push(`${names(both)} 님은 '${target.parentName}' 그룹을 맡아 이 ${kind()}도 함께 맡습니다.`);
        }
        if (left.length) {
            lines.push(`'${target.parentName}' 그룹을 맡은 ${names(left)} 님은 이 ${kind()}을 맡지 않습니다.`);
        }
        part("take-keepers").hidden = readOnly || left.length === 0;
        part("take-keepers").textContent = `${names(left)} 넣기`;
        leftOut = left;
        part("parent-keepers").textContent = lines.join(" ");
    }

    function show(view) {
        matrix = view;
        render(matrix.inherited ? matrix.parentRows : matrix.rows);
        describe();
        start = stateOf(grants());
    }

    async function open(button) {
        const asked = { ...button.dataset, row: button.closest("tr, section")?.dataset.id };
        target = asked;
        matrix = null;
        // Looking only: a row's own data-read-only (the overview lists kinds of several menus), else the page's menu.
        readOnly = target.readOnly === undefined ? document.body.classList.contains("admin-read-only")
            : target.readOnly === "true";
        save.hidden = readOnly;
        part("title").textContent = `${target.name} 권한`;
        part("status").textContent = "불러오는 중…";
        part("content").hidden = part("hidden").hidden = part("below").hidden = errors.hidden = inherit.hidden = true;
        save.disabled = true;
        dialog.showModal();
        try {
            const view = await request(path());
            if (target !== asked || !dialog.open) {
                return;
            }
            show(view);
            window.adminDialogs.watch(dialog, () => stateOf(grants()) + part("keeper").value);
            part("content").hidden = false;
            save.disabled = false;
        } catch (error) {
            if (target === asked) {
                part("status").textContent = "";
                window.adminApi.showErrors(errors, error);
            }
        }
    }

    const send = (chosen, message) => window.adminDialogs.goOn(dialog, {
        submit: save,
        failed: error => window.adminApi.showErrors(errors, error),
        async save() {
            window.adminApi.requireSame(matrix, await request(path()), { dialog });
            return { id: target.row, view: await request(path(), { method: "PUT", json: { grants: chosen } }) };
        },
        message: () => message,
        after({ view }) {
            errors.hidden = true;
            show(view);
            if (chosen.length && view.inherited) {
                part("status").textContent = `'${target.parentName}' 그룹과 똑같아서 이제 그룹을 따라갑니다. 그룹의 권한을 바꾸면 여기도 바뀝니다.`;
                part("status").scrollIntoView({ block: "nearest" });
            }
        }
    });

    async function saving(work) {
        save.disabled = inherit.disabled = true;
        try {
            await work();
        } finally {
            save.disabled = inherit.disabled = false;
        }
    }

    part("take-keepers").addEventListener("click", () => {
        keepers.add(leftOut);
        part("keeper").focus();
    });
    save.addEventListener("click", () => saving(async () => {
        if (!await keepers.settle()) {
            return; // Said under the box.
        }
        const chosen = grants();
        if (matrix.inherited && target.parentKey && stateOf(chosen) === start) {
            // Saving would cut it off from its group for nothing.
            errors.hidden = true;
            part("status").textContent = `바꾼 것이 없어 '${target.name}'은(는) 그대로 '${target.parentName}' 그룹과 같습니다.`;
            part("status").scrollIntoView({ block: "nearest" });
            return;
        }
        if (!chosen.length) {
            // The server takes an empty table as "follow the parent", which would open it to the parent's readers.
            window.adminApi.showErrors(errors, { status: 400,
                message: `맡은 사람이 없어 아무도 쓸 수 없게 됩니다. 맡을 사람을 넣거나, 쓰지 않으려면 "수정"에서 ${kind()}을 닫으세요.` });
            return;
        }
        await send(chosen, `'${target.name}' 권한을 저장했습니다.`);
    }));
    inherit.addEventListener("click", () => saving(() =>
        send([], `'${target.name}'의 권한이 이제 '${target.parentName}' 그룹과 같습니다.`)));

    function attach(selector) {
        for (const button of document.querySelectorAll(selector)) {
            button.addEventListener("click", () => open(button));
        }
    }

    /** The level, member groups and members with the permission, as the overview says it. */
    function who(rows, permission) {
        const level = lowest(rows, permission);
        const everyMember = level && Number(level.subjectKey) <= 2;
        const others = rows.filter(row => row.subjectType !== LEVEL && row.granted.includes(permission)
            && !(row.subjectType === USER && permission !== MANAGE && manages(row)) && !(everyMember && row.subjectType !== USER));
        return [level, ...others].filter(Boolean).map(row => row.label).join(", ") || (permission === MANAGE ? "없음" : NOBODY_ELSE);
    }

    window.adminAcl = { attach, who, names: { ...asks, MANAGE: "맡은 사람" } };
})();
