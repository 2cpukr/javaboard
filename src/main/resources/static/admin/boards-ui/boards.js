"use strict";

const request = window.adminApi.client("../api/admin/boards");

const labels = {
    groupId: "게시판 그룹", code: "영문 주소", name: "이름", description: "설명", pageRows: "한 쪽에 보이는 글",
    deletedCommentDisplay: "지운 댓글", active: "게시판 열기",
    useRecommend: "추천", useDisrecommend: "비추천", showVotesInList: "목록에 추천 수 보이기", useReport: "신고", findAds: "AI로 광고 글 찾기", usePoll: "투표 넣기", useGiveaway: "추첨 넣기", listUnderPost: "글 아래 목록", commentPhotos: "댓글에 사진", commentVideos: "댓글에 동영상 링크", useCollection: "내 글 모음에 넣기", useScrap: "스크랩", secretMode: "비밀글", secretPostsShared: "비밀글을 볼 수 있는 사람", secretCommentsShared: "비밀 댓글을 볼 수 있는 사람", editLockComments: "수정을 막는 댓글 수", deleteLockComments: "삭제를 막는 댓글 수", authorClosesComments: "글쓴이가 댓글 닫기", closeCommentsFrom: "글쓴이가 닫을 수 있는 댓글 수", listScope: "보이는 글",
    useAttachment: "파일 첨부", attachmentMaxCount: "글 하나에 파일 수", attachmentMaxMb: "파일 하나의 크기",
    attachmentExtensions: "허용 확장자", attachmentImagesOnly: "이미지만 첨부", attachmentImagePosition: "첨부 사진 자리",
    attachmentImageWidth: "사진 최대 너비", attachmentOriginalView: "원본 보기",
    contentEditor: "본문 입력", editorImageMaxMb: "편집기 사진 크기", newMarkHours: "새 글 표시", skin: "스킨", latestSkin: "최신글 스킨",
    popularEnabled: "인기글 뽑기", popularMinRecommends: "인기글 추천 수", popularMinViews: "인기글 조회 수", popularMinimums: "인기글 기준", showGlobalNotices: "그룹·전체 공지 보이기", photoFilter: "사진 글만 단추", categoryMode: "카테고리", categories: "카테고리 목록",
    copy: "다른 게시판 설정 복사"
};

// The settings a board can take from another (everything but its group, code, name, description, place and state),
// as [field, data-* key of the edit button, kind, group]; the group is the one of #board-setting-tabs the field is under,
// and the 가져올 묶음 box that copies it.
const SETTINGS = [
    ["skin", "skin", "", "skin"], ["latestSkin", "latestSkin", "", "skin"],
    ["pageRows", "pageRows", "", "list"], ["newMarkHours", "newMarkHours", "", "list"],
    ["showGlobalNotices", "showGlobalNotices", "check", "list"], ["listScope", "listScope", "", "list"],
    ["photoFilter", "photoFilter", "check", "list"], ["popularEnabled", "popularEnabled", "check", "list"],
    ["popularMinRecommends", "popularMinRecommends", "", "list"], ["popularMinViews", "popularMinViews", "", "list"],
    ["categoryMode", "categoryMode", "", "write"], ["categories", "categories", "categories", "write"],
    ["secretMode", "secretMode", "", "write"], ["secretPostsShared", "secretPostsShared", "", "write"],
    ["editLockComments", "editLockComments", "", "write"], ["deleteLockComments", "deleteLockComments", "", "write"], ["contentEditor", "contentEditor", "", "write"],
    ["editorImageMaxMb", "editorImageMaxMb", "", "write"], ["usePoll", "usePoll", "check", "write"],
    ["useGiveaway", "useGiveaway", "check", "write"],
    ["useAttachment", "useAttachment", "check", "files"], ["attachmentMaxCount", "attachmentMaxCount", "", "files"],
    ["attachmentMaxMb", "attachmentMaxMb", "", "files"], ["attachmentExtensions", "attachmentExtensions", "", "files"],
    ["attachmentImagesOnly", "attachmentImagesOnly", "check", "files"],
    ["attachmentImagePosition", "attachmentImagePosition", "", "files"],
    ["attachmentImageWidth", "attachmentImageWidth", "", "files"],
    ["attachmentOriginalView", "attachmentOriginalView", "check", "files"],
    ["useRecommend", "useRecommend", "check", "view"], ["useDisrecommend", "useDisrecommend", "check", "view"],
    ["showVotesInList", "showVotesInList", "check", "view"], ["useScrap", "useScrap", "check", "view"],
    ["useCollection", "useCollection", "check", "view"], ["useReport", "useReport", "check", "view"],
    ["findAds", "findAds", "check", "view"],
    ["listUnderPost", "listUnderPost", "check", "view"],
    ["deletedCommentDisplay", "commentDisplay", "", "comments"], ["commentPhotos", "commentPhotos", "check", "comments"],
    ["commentVideos", "commentVideos", "check", "comments"], ["secretCommentsShared", "secretCommentsShared", "", "comments"],
    ["authorClosesComments", "authorClosesComments", "check", "comments"], ["closeCommentsFrom", "closeCommentsFrom", "", "comments"]
];

// The setting groups of the board form: the line on top shows one at a time. Without JavaScript
// the line stays hidden and every group shows.
const settingGroups = (() => {
    const nav = document.querySelector("#board-setting-tabs");
    const { show } = window.adminTabs.attach({
        nav,
        sections: document.querySelectorAll(".board-setting-group"),
        idOf: group => group.dataset.group
    });
    const shown = document.querySelector(".opt-dialog-groups");
    nav.addEventListener("click", () => { shown.scrollTop = 0; });

    // 권한·포인트·양식·스킨 설정 are saved by their own dialogs (the buttons on the board's row): the buttons under the
    // groups, and 스킨 설정 in the 스킨 group, close this dialog (asking first about changes) and open that one, for a board that is already saved.
    // Once something was saved here the list is loaded again as this closes: the other one opens after that (#extra-<button>:<id>).
    let boardId = null;
    const extras = [...document.querySelectorAll("#board-form .board-extra")];
    const rowButton = (open, id = boardId, page = document) => id === null ? null : page.querySelector(
        `.edit-board[data-id="${CSS.escape(id)}"]`)?.closest("tr")?.querySelector(`.${open}`);
    for (const extra of extras) {
        extra.addEventListener("click", async () => {
            const dialog = extra.closest("dialog");
            const later = window.adminDialogs.reloads(dialog);
            if (!await window.adminDialogs.close(dialog, extra)) {
                return;
            }
            if (later) {
                history.replaceState(history.state, "", `#extra-${extra.dataset.open}:${boardId}`);
            } else {
                rowButton(extra.dataset.open)?.click();
            }
        });
    }

    /** The dialog is for this board of the page (the list as the server has it now), the group shown stays. */
    function isFor(id, page) {
        boardId = id;
        for (const extra of extras) {
            // A board's skin without settings has no 스킨 설정; a new board has none of them until it is saved.
            extra.disabled = !rowButton(extra.dataset.open, id, page);
        }
        document.querySelector("#board-extra-note").hidden = id !== null;
    }

    function open(id, page) {
        isFor(id, page);
        show("basic");
        shown.scrollTop = 0;
    }

    return { show, open, isFor, rowButton };
})();

function fillSettings(fields, data, groups = null) {
    for (const [name, key, kind, group] of SETTINGS) {
        if (groups && !groups.includes(group)) {
            continue;
        }
        if (kind === "check") {
            fields[name].checked = data[key] === "true";
        } else if (kind === "categories" && groups) {
            // Copied from another board: its names are added, the board's own (and their posts) stay.
            fields[name].value = window.boardCategories.merge(fields[name].value, data[key]);
        } else {
            fields[name].value = data[key] ?? "";
        }
    }
    window.boardCategories.show();
}

// A file size over the site's limit of one file (the box's max) says so under its row, with where that limit is changed.
// The limit is read anew when the administrator comes back from there, in the tab the link opened.
const fileLimit = (() => {
    const form = document.querySelector("#board-form");
    const boxes = [form.elements.attachmentMaxMb, form.elements.editorImageMaxMb];
    const warning = box => box.closest(".opt-row").querySelector("[data-over-limit]");

    /** @param page the page as the server has it now, null for the limit as known */
    function show(page = null) {
        for (const box of boxes) {
            const now = page?.getElementById(box.id);
            if (now) {
                box.max = now.max;
                warning(box).replaceChildren(...document.importNode(warning(now), true).childNodes);
            }
            warning(box).hidden = !(Number(box.value) > Number(box.max));
        }
    }

    form.addEventListener("input", ({ target }) => boxes.includes(target) && show());
    document.addEventListener("visibilitychange", async () => {
        if (document.visibilityState === "visible" && boxes.some(box => !warning(box).hidden)) {
            const html = await window.adminApi.client(location.pathname)("", { html: true }).catch(() => null);
            if (html) {
                show(new DOMParser().parseFromString(html, "text/html"));
            }
        }
    });
    return { show };
})();

function settingValues(fields) {
    return SETTINGS.map(([name, , kind]) => kind === "check" ? fields[name].checked : fields[name].value);
}

const skinChange = window.boardSkinChange(document.querySelector("#board-form"), labels);

// 다른 게시판 설정 복사: the button at the top opens a dialog to pick a board and the groups to take (the names of
// the groups); 적용 fills those settings of the board form from that board's edit button, as the server had it when the form
// was opened, and names what changed (nothing is saved until 저장). The checked extras (권한·포인트·양식·안내문·스킨 설정)
// are copied by the server with the board.
const copy = (() => {
    const dialog = document.querySelector("#copy-dialog");
    const form = document.querySelector("#copy-form");
    const from = form.querySelector("#copy-from");
    const errors = document.querySelector("#copy-errors");
    const summary = document.querySelector("#copy-summary");
    /** The extras by the name of their box, as the server calls them. */
    const extraFields = { copyAcl: "acl", copyPoints: "points", copyWriteTexts: "writeTexts", copySkinOptions: "skinOptions" };
    let before = null;
    let fieldsInUse = null;
    let ownId = null;
    let boards = []; // The edit buttons' data-*.
    // What 적용 leaves to be copied on saving: { from: the board's id, and true for each extra }.
    let chosen = null;

    function reset(fields, id, page) {
        fieldsInUse = fields;
        ownId = id;
        if (page) {
            boards = [...page.querySelectorAll(".edit-board")].map(({ dataset }) => dataset);
        }
        before = null;
        chosen = null;
        summary.hidden = true;
    }

    document.querySelector("#open-copy").addEventListener("click", () => {
        form.reset();
        errors.hidden = true;
        from.replaceChildren(new Option("게시판을 고르세요", ""));
        for (const { id, name, code } of boards) {
            if (id !== ownId) {
                from.append(new Option(`${name} (${code})`, id));
            }
        }
        dialog.showModal();
    });

    form.addEventListener("submit", event => {
        event.preventDefault();
        const data = boards.find(({ id }) => id === from.value);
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
        fileLimit.show();
        skinChange.reset();
        const extraNames = Object.keys(extraFields).filter(name => form.elements[name].checked);
        chosen = extraNames.length ? { from: from.value, ...Object.fromEntries(extraNames.map(name => [extraFields[name], true])) } : null;
        const now = settingValues(fields);
        const changed = SETTINGS.filter((setting, index) => now[index] !== before[index]).map(([name]) => labels[name]);
        const extras = extraNames.map(name => form.elements[name].closest("label").textContent.trim());
        summary.textContent = `'${data.name}' 설정을 가져왔습니다. `
            + (changed.length ? `바뀐 설정 ${changed.length}개: ${changed.join(", ")}. ` : "바뀐 설정이 없습니다. ")
            + (extras.length ? `저장할 때 함께 복사: ${extras.join(", ")}. ` : "") + "저장해야 적용됩니다.";
        summary.hidden = false;
        dialog.close();
    });

    return { reset, chosen: () => chosen };
})();

/** Fills the form with a board's data-*. */
function fillBoard(fields, data) {
    fields.groupId.value = data.groupId;
    fields.code.value = data.code;
    fields.name.value = data.name;
    fields.description.value = data.description ?? "";
    fields.active.checked = data.active === "true";
    fillSettings(fields, data);
}

const openBoard = window.adminDialogs.editor({
    dialog: document.querySelector("#board-dialog"),
    title: document.querySelector("#board-title"),
    titles: { create: "게시판 만들기", edit: "게시판 수정" },
    createButton: "#open-create",
    editButtons: ".edit-board",
    errors: document.querySelector("#board-errors"),
    submit: document.querySelector("#board-submit"),
    labels,
    readonlyWhenEditing: ["code"],
    fresh: true,
    fill(fields, data, page) {
        if (data) {
            fillBoard(fields, data);
        } else {
            fields.categories.value = "";
            window.boardCategories.show();
        }
        document.querySelector("#board-dialog-name").textContent = data?.name ?? "";
        skinChange.reset();
        fileLimit.show(page);
        copy.reset(fields, data?.id ?? null, page);
        settingGroups.open(data?.id ?? null, page);
    },
    save(id, fields) {
        const categories = window.boardCategories.payload();
        return request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: {
                groupId: fields.groupId.value, code: fields.code.value, name: fields.name.value,
                description: fields.description.value, pageRows: fields.pageRows.value,
                deletedCommentDisplay: fields.deletedCommentDisplay.value,
                active: fields.active.checked, useRecommend: fields.useRecommend.checked,
                useDisrecommend: fields.useDisrecommend.checked, showVotesInList: fields.showVotesInList.checked,
                useReport: fields.useReport.checked, findAds: fields.findAds.checked, usePoll: fields.usePoll.checked, useScrap: fields.useScrap.checked, secretMode: fields.secretMode.value, secretPostsShared: fields.secretPostsShared.value === "true", secretCommentsShared: fields.secretCommentsShared.value === "true", editLockComments: fields.editLockComments.value, deleteLockComments: fields.deleteLockComments.value, authorClosesComments: fields.authorClosesComments.checked, closeCommentsFrom: fields.closeCommentsFrom.value, listScope: fields.listScope.value,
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
                showGlobalNotices: fields.showGlobalNotices.checked,
                useGiveaway: fields.useGiveaway.checked,
                listUnderPost: fields.listUnderPost.checked, photoFilter: fields.photoFilter.checked,
                commentPhotos: fields.commentPhotos.checked, commentVideos: fields.commentVideos.checked,
                useCollection: fields.useCollection.checked,
                categoryMode: fields.categoryMode.value, categories, copy: copy.chosen()
            }
        });
    },
    doneMessage: (fields, adding) => `게시판 '${fields.name.value.trim()}'을(를) ${adding ? "만들었" : "수정했"}습니다.`,
    // From here on the form is of what the server stored: new categories have their ids (sent without one again, they
    // would be made anew and their posts lose them), and what was to be copied is copied.
    stays(board, page) {
        const fields = document.querySelector("#board-form").elements;
        const id = String(board.id);
        const now = settingGroups.rowButton("edit-board", id, page ?? document)?.dataset;
        if (page && now) {
            fillBoard(fields, now);
        } else {
            window.boardCategories.stored(board.categories);
        }
        document.querySelector("#board-dialog-name").textContent = board.name;
        skinChange.reset();
        fileLimit.show(page);
        copy.reset(fields, id, page);
        settingGroups.isFor(id, page ?? document);
    }
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-board",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `게시판 '${name}'을(를) 삭제했습니다.`
});

window.adminAcl.attach(".edit-acl");

// A link from another screen (신고 관리) opens a board's settings: #board-<id>, or #board-<id>:<setting group>.
window.adminDialogs.fromAddress("board-", async rest => {
    const [id, group] = rest.split(":");
    const button = document.querySelector(`.edit-board[data-id="${CSS.escape(id)}"]`);
    if (button) {
        await openBoard(button);
        if (group) {
            settingGroups.show(group);
        }
    }
});

// 권한·포인트·양식·스킨 설정 of a board just saved, once every script has wired its buttons.
document.addEventListener("DOMContentLoaded", () => window.adminDialogs.fromAddress("extra-", rest => {
    const [open, id] = rest.split(":");
    settingGroups.rowButton(CSS.escape(open), id)?.click();
}));
