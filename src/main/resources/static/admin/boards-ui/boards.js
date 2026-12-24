"use strict";

const request = window.adminApi.client("../api/admin/boards");

const labels = {
    groupId: "게시판 그룹", code: "코드", name: "이름", description: "설명", pageRows: "목록 글 수",
    deletedCommentDisplay: "삭제된 댓글 표시", active: "활성",
    useRecommend: "추천 사용", useDisrecommend: "비추천 사용", showVotesInList: "글 목록에 추천 수 표시", useReport: "신고 사용", usePoll: "투표 사용", useGiveaway: "나눔 신청 사용", listUnderPost: "글 아래 목록", commentPhotos: "댓글에 사진", commentVideos: "댓글에 동영상 링크", useCollection: "내 글 모음에 넣기 허용", useScrap: "스크랩 가능", secretMode: "비밀글", listScope: "목록 범위",
    useAttachment: "첨부 사용", attachmentMaxCount: "글당 파일 수", attachmentMaxMb: "파일당 최대 크기",
    attachmentExtensions: "허용 확장자", attachmentImagesOnly: "이미지만 첨부", attachmentImagePosition: "이미지 표시 위치",
    attachmentImageWidth: "이미지 최대 너비", attachmentOriginalView: "원본 보기 허용",
    contentEditor: "본문 입력 방식", editorImageMaxMb: "편집기 이미지 최대 크기", newMarkHours: "새 글 표시", skin: "스킨", latestSkin: "최신글 스킨",
    popularEnabled: "인기글 선정", popularMinRecommends: "인기글 추천 수", popularMinViews: "인기글 조회 수", popularMinimums: "인기글 기준", showGlobalNotices: "전체 공지", photoFilter: "사진 글만 보기", categoryMode: "카테고리", categories: "카테고리 목록"
};

// The settings a board can take from another (everything but its group, code, name, description, place and state),
// as [field, data-* key of the edit button, kind, group]; the group is the tag (board-setting-tabs) the field is under,
// and the 가져올 묶음 box that copies it.
const SETTINGS = [
    ["skin", "skin", "", "basic"], ["latestSkin", "latestSkin", "", "basic"],
    ["pageRows", "pageRows", "", "list"], ["newMarkHours", "newMarkHours", "", "list"],
    ["showGlobalNotices", "showGlobalNotices", "notices", "list"], ["listScope", "listScope", "", "list"],
    ["photoFilter", "photoFilter", "check", "list"], ["listUnderPost", "listUnderPost", "check", "list"], ["popularEnabled", "popularEnabled", "check", "list"],
    ["popularMinRecommends", "popularMinRecommends", "", "list"], ["popularMinViews", "popularMinViews", "", "list"],
    ["categoryMode", "categoryMode", "", "write"], ["categories", "categories", "categories", "write"],
    ["secretMode", "secretMode", "", "write"], ["contentEditor", "contentEditor", "", "write"],
    ["editorImageMaxMb", "editorImageMaxMb", "", "write"], ["usePoll", "usePoll", "check", "write"],
    ["useGiveaway", "useGiveaway", "check", "write"],
    ["useAttachment", "useAttachment", "check", "files"], ["attachmentMaxCount", "attachmentMaxCount", "", "files"],
    ["attachmentMaxMb", "attachmentMaxMb", "", "files"], ["attachmentExtensions", "attachmentExtensions", "", "files"],
    ["attachmentImagesOnly", "attachmentImagesOnly", "check", "files"],
    ["attachmentImagePosition", "attachmentImagePosition", "", "files"],
    ["attachmentImageWidth", "attachmentImageWidth", "", "files"],
    ["attachmentOriginalView", "attachmentOriginalView", "check", "files"],
    ["deletedCommentDisplay", "commentDisplay", "", "comments"], ["commentPhotos", "commentPhotos", "check", "comments"],
    ["commentVideos", "commentVideos", "check", "comments"], ["useRecommend", "useRecommend", "check", "comments"],
    ["useDisrecommend", "useDisrecommend", "check", "comments"],
    ["showVotesInList", "showVotesInList", "check", "comments"], ["useReport", "useReport", "check", "comments"],
    ["useScrap", "useScrap", "check", "comments"], ["useCollection", "useCollection", "check", "comments"]
];

// The setting groups of the board form: the tags at its top show one group at a time, so the long form needs no
// scrolling. Without JavaScript the tags stay hidden and every group shows.
const settingGroups = (() => {
    const nav = document.querySelector("#board-setting-tabs");
    const { show } = window.adminTabs.attach({
        nav,
        sections: document.querySelectorAll(".board-setting-group"),
        idOf: group => group.dataset.group
    });

    // 권한·포인트·양식·스킨 설정 are saved by their own dialogs (the buttons on the board's row): the buttons beside the
    // tags close this dialog (asking first about changes) and open that one, for a board that is already saved.
    let boardId = null;
    const extras = [...nav.querySelectorAll(".board-extra")];
    const rowButton = open => boardId === null ? null : document.querySelector(
        `.edit-board[data-id="${CSS.escape(boardId)}"]`)?.closest("tr")?.querySelector(`.${open}`);
    for (const extra of extras) {
        extra.addEventListener("click", async () => {
            const target = rowButton(extra.dataset.open);
            if (target && await window.adminDialogs.close(extra.closest("dialog"), extra)) {
                target.click();
            }
        });
    }

    function open(id) {
        boardId = id;
        for (const extra of extras) {
            // A board's skin without settings has no 스킨 설정; a new board has none of them until it is saved.
            extra.disabled = !rowButton(extra.dataset.open);
        }
        show("basic");
    }

    return { show, open };
})();

function fillSettings(fields, data, groups = null) {
    for (const [name, key, kind, group] of SETTINGS) {
        if (groups && !groups.includes(group)) {
            continue;
        }
        if (kind === "check") {
            fields[name].checked = data[key] === "true";
        } else if (kind === "notices") {
            fields[name].value = data[key] === "false" ? "false" : "true";
        } else if (kind === "categories" && groups) {
            // Copied from another board: its names are added, the board's own (and their posts) stay.
            fields[name].value = window.boardCategories.merge(fields[name].value, data[key]);
        } else {
            fields[name].value = data[key] ?? "";
        }
    }
    window.boardCategories.show();
}

function settingValues(fields) {
    return SETTINGS.map(([name, , kind]) => kind === "check" ? fields[name].checked : fields[name].value);
}

// 다른 게시판 설정 복사: the button above the tags opens a dialog to pick a board and the groups to take (the names of
// the tags); 적용 fills those settings of the board form from that board's edit button and names what changed (nothing
// is saved until 저장). The checked extras (권한·포인트·양식·안내문·스킨 설정) are copied through their own screens' APIs
// after the board is saved.
const copy = (() => {
    const dialog = document.querySelector("#copy-dialog");
    const form = document.querySelector("#copy-form");
    const from = form.querySelector("#copy-from");
    const errors = document.querySelector("#copy-errors");
    const summary = document.querySelector("#copy-summary");
    const extraFields = ["copyAcl", "copyPoints", "copyWriteTexts", "copySkinOptions"];
    let before = null;
    let fieldsInUse = null;
    let ownId = null;
    // What 적용 took: the board's id and skin, and the extras to copy on saving.
    let chosen = null;

    const sourceOf = id => id ? document.querySelector(`.edit-board[data-id="${CSS.escape(id)}"]`)?.dataset : null;

    function reset(fields, id) {
        fieldsInUse = fields;
        ownId = id;
        before = null;
        chosen = null;
        summary.hidden = true;
    }

    document.querySelector("#open-copy").addEventListener("click", () => {
        form.reset();
        errors.hidden = true;
        from.replaceChildren(new Option("게시판을 고르세요", ""));
        for (const button of document.querySelectorAll(".edit-board")) {
            if (button.dataset.id !== String(ownId ?? "")) {
                from.append(new Option(`${button.dataset.name} (${button.dataset.code})`, button.dataset.id));
            }
        }
        dialog.showModal();
    });

    form.addEventListener("submit", event => {
        event.preventDefault();
        const data = sourceOf(from.value);
        if (!data) {
            window.adminApi.showErrors(errors, { status: 400, message: "가져올 게시판을 고르세요." });
            return;
        }
        const fields = fieldsInUse;
        before ??= settingValues(fields);
        SETTINGS.forEach(([name, , kind], index) => {
            fields[name][kind === "check" ? "checked" : "value"] = before[index];
        });
        const groups = [...form.querySelectorAll("input[name=copyGroup]:checked")].map(box => box.value);
        fillSettings(fields, data, groups);
        chosen = { id: from.value, skin: data.skin };
        for (const name of extraFields) {
            chosen[name] = form.elements[name].checked;
        }
        const now = settingValues(fields);
        const changed = SETTINGS.filter((setting, index) => now[index] !== before[index]).map(([name]) => labels[name]);
        const extras = extraFields.filter(name => chosen[name])
            .map(name => form.elements[name].closest("label").textContent.trim());
        summary.textContent = `'${data.name}' 설정을 가져왔습니다. `
            + (changed.length ? `바뀐 설정 ${changed.length}개: ${changed.join(", ")}. ` : "바뀐 설정이 없습니다. ")
            + (extras.length ? `저장할 때 함께 복사: ${extras.join(", ")}. ` : "") + "저장해야 적용됩니다.";
        summary.hidden = false;
        dialog.close();
    });

    async function copyOne(path, target, transform = value => value) {
        const value = await request(`${encodeURIComponent(chosen.id)}/${path}`);
        await request(`${encodeURIComponent(target)}/${path}`, { method: "PUT", json: transform(value) });
    }

    async function copyExtras(target, fields) {
        if (!chosen || !target) {
            return;
        }
        if (chosen.copyPoints) {
            await copyOne("points", target);
        }
        if (chosen.copyWriteTexts) {
            await copyOne("write-texts", target);
        }
        if (chosen.copySkinOptions && fields.skin.value === chosen.skin) {
            await copyOne("skin-options", target, view => ({
                values: Object.fromEntries(view.options.map(option => [option.name, option.value]))
            }));
        }
        if (chosen.copyAcl) {
            const acl = window.adminApi.client("../api/admin/acl/BOARD");
            const matrix = await acl(encodeURIComponent(chosen.id));
            const grants = matrix.inherited ? [] : matrix.rows.flatMap(row => [...row.granted].map(permission =>
                ({ subjectType: row.subjectType, subjectKey: row.subjectKey, permission })));
            await acl(encodeURIComponent(target), { method: "PUT", json: { grants } });
        }
    }

    return { reset, extras: copyExtras };
})();

window.adminDialogs.editor({
    dialog: document.querySelector("#board-dialog"),
    title: document.querySelector("#board-title"),
    titles: { create: "게시판 만들기", edit: "게시판 수정" },
    createButton: "#open-create",
    editButtons: ".edit-board",
    errors: document.querySelector("#board-errors"),
    submit: document.querySelector("#board-submit"),
    labels,
    readonlyWhenEditing: ["code"],
    fill(fields, data) {
        if (data) {
            fields.groupId.value = data.groupId;
            fields.code.value = data.code;
            fields.name.value = data.name;
            fields.description.value = data.description ?? "";
            fields.active.checked = data.active === "true";
            fillSettings(fields, data);
        } else {
            fields.categories.value = "";
            window.boardCategories.show();
        }
        copy.reset(fields, data?.id ?? null);
        settingGroups.open(data?.id ?? null);
    },
    async save(id, fields) {
        const categories = window.boardCategories.payload();
        const saved = await request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: {
                groupId: fields.groupId.value, code: fields.code.value, name: fields.name.value,
                description: fields.description.value, pageRows: fields.pageRows.value,
                deletedCommentDisplay: fields.deletedCommentDisplay.value,
                active: fields.active.checked, useRecommend: fields.useRecommend.checked,
                useDisrecommend: fields.useDisrecommend.checked, showVotesInList: fields.showVotesInList.checked,
                useReport: fields.useReport.checked, usePoll: fields.usePoll.checked, useScrap: fields.useScrap.checked, secretMode: fields.secretMode.value, listScope: fields.listScope.value,
                useAttachment: fields.useAttachment.checked, attachmentMaxCount: fields.attachmentMaxCount.value,
                attachmentMaxMb: fields.attachmentMaxMb.value, attachmentExtensions: fields.attachmentExtensions.value,
                attachmentImagesOnly: fields.attachmentImagesOnly.checked,
                attachmentImagePosition: fields.attachmentImagePosition.value,
                attachmentImageWidth: fields.attachmentImageWidth.value,
                attachmentOriginalView: fields.attachmentOriginalView.checked,
                contentEditor: fields.contentEditor.value, editorImageMaxMb: fields.editorImageMaxMb.value,
                newMarkHours: fields.newMarkHours.value, skin: fields.skin.value,
                latestSkin: fields.latestSkin.value, popularEnabled: fields.popularEnabled.checked,
                popularMinRecommends: fields.popularMinRecommends.value || 0, popularMinViews: fields.popularMinViews.value || 0,
                showGlobalNotices: fields.showGlobalNotices.value !== "false",
                useGiveaway: fields.useGiveaway.checked,
                listUnderPost: fields.listUnderPost.checked, photoFilter: fields.photoFilter.checked,
                commentPhotos: fields.commentPhotos.checked, commentVideos: fields.commentVideos.checked,
                useCollection: fields.useCollection.checked,
                categoryMode: fields.categoryMode.value, categories
            }
        });
        await copy.extras(id ?? saved?.id, fields);
        return saved;
    },
    doneMessage: (fields, adding) => `게시판 '${fields.name.value.trim()}'을(를) ${adding ? "만들었" : "수정했"}습니다.`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-board",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `게시판 '${name}'을(를) 삭제했습니다.`
});

// A skin may suggest settings (data-settings="name=value ..."), e.g. 1:1 문의: always secret, own posts only.
const boardForm = document.querySelector("#board-dialog");
boardForm.querySelector("[name=skin]").addEventListener("change", event => {
    const settings = event.target.selectedOptions[0]?.dataset.settings ?? "";
    for (const pair of settings.split(" ").filter(Boolean)) {
        const [name, value] = pair.split("=");
        const field = boardForm.querySelector(`[name="${name}"]`);
        if (field?.type === "checkbox") {
            field.checked = value === "true";
        } else if (field) {
            field.value = value;
        }
    }
});

window.adminAcl.attach(".edit-acl");

// A link from another screen (신고 관리) opens a board's settings: #board-<id>, or #board-<id>:<setting group>.
window.adminDialogs.fromAddress("board-", rest => {
    const [id, group] = rest.split(":");
    const button = document.querySelector(`.edit-board[data-id="${CSS.escape(id)}"]`);
    button?.click();
    if (button && group) {
        settingGroups.show(group);
    }
});
