"use strict";

const request = window.adminApi.client("../api/admin/boards");

const labels = {
    groupId: "게시판 그룹", code: "코드", name: "이름", description: "설명", pageRows: "목록 글 수",
    deletedCommentDisplay: "삭제된 댓글 표시", sortOrder: "정렬 순서", active: "활성",
    useRecommend: "추천 사용", useDisrecommend: "비추천 사용", showVotesInList: "글 목록에 추천 수 표시", useReport: "신고 사용", usePoll: "투표 사용", useGiveaway: "나눔 신청 사용", listUnderPost: "글 아래 목록", commentPhotos: "댓글에 사진", commentVideos: "댓글에 동영상 링크", useScrap: "스크랩 가능", secretMode: "비밀글", listScope: "목록 범위",
    useAttachment: "첨부 사용", attachmentMaxCount: "글당 파일 수", attachmentMaxMb: "파일당 최대 크기",
    attachmentExtensions: "허용 확장자", attachmentImagesOnly: "이미지만 첨부", attachmentImagePosition: "이미지 표시 위치",
    attachmentImageWidth: "이미지 최대 너비", attachmentOriginalView: "원본 보기 허용",
    contentEditor: "본문 입력 방식", editorImageMaxMb: "편집기 이미지 최대 크기", newMarkHours: "새 글 표시", skin: "스킨", latestSkin: "최신글 스킨",
    popularEnabled: "인기글 선정", popularMinRecommends: "인기글 추천 수", popularMinViews: "인기글 조회 수", popularMinimums: "인기글 기준", showGlobalNotices: "전체 공지"
};

// The settings a board can take from another (everything but its group, code, name, description, place and state),
// as [field, data-* key of the edit button, kind].
const SETTINGS = [
    ["pageRows", "pageRows"], ["deletedCommentDisplay", "commentDisplay"],
    ["useRecommend", "useRecommend", "check"], ["useDisrecommend", "useDisrecommend", "check"],
    ["showVotesInList", "showVotesInList", "check"], ["useReport", "useReport", "check"], ["usePoll", "usePoll", "check"],
    ["useGiveaway", "useGiveaway", "check"], ["listUnderPost", "listUnderPost", "check"],
    ["commentPhotos", "commentPhotos", "check"], ["commentVideos", "commentVideos", "check"],
    ["useScrap", "useScrap", "check"], ["secretMode", "secretMode"], ["listScope", "listScope"],
    ["useAttachment", "useAttachment", "check"], ["attachmentMaxCount", "attachmentMaxCount"],
    ["attachmentMaxMb", "attachmentMaxMb"], ["attachmentExtensions", "attachmentExtensions"],
    ["attachmentImagesOnly", "attachmentImagesOnly", "check"], ["attachmentImagePosition", "attachmentImagePosition"],
    ["attachmentImageWidth", "attachmentImageWidth"], ["attachmentOriginalView", "attachmentOriginalView", "check"],
    ["contentEditor", "contentEditor"], ["editorImageMaxMb", "editorImageMaxMb"], ["newMarkHours", "newMarkHours"],
    ["skin", "skin"], ["latestSkin", "latestSkin"], ["popularEnabled", "popularEnabled", "check"],
    ["popularMinRecommends", "popularMinRecommends"], ["popularMinViews", "popularMinViews"],
    ["showGlobalNotices", "showGlobalNotices", "notices"]
];

function fillSettings(fields, data) {
    for (const [name, key, kind] of SETTINGS) {
        if (kind === "check") {
            fields[name].checked = data[key] === "true";
        } else if (kind === "notices") {
            fields[name].value = data[key] === "false" ? "false" : "true";
        } else {
            fields[name].value = data[key] ?? "";
        }
    }
}

function settingValues(fields) {
    return SETTINGS.map(([name, , kind]) => kind === "check" ? fields[name].checked : fields[name].value);
}

// 다른 게시판 설정 가져오기: picking a board fills the settings from its edit button (nothing is saved until 저장) and
// names what changed; the checked extras (권한·포인트·양식·안내문·스킨 설정) are copied through their own screens'
// APIs after the board is saved.
const copy = (() => {
    const from = document.querySelector("#copy-from");
    const summary = document.querySelector("#copy-summary");
    const extraFields = ["copyAcl", "copyPoints", "copyWriteTexts", "copySkinOptions"];
    let before = null;
    let fieldsInUse = null;

    function source() {
        return from.value ? document.querySelector(`.edit-board[data-id="${CSS.escape(from.value)}"]`)?.dataset : null;
    }

    function reset(fields, ownId) {
        fieldsInUse = fields;
        before = null;
        from.replaceChildren(new Option("가져오지 않음", ""));
        for (const button of document.querySelectorAll(".edit-board")) {
            if (button.dataset.id !== String(ownId ?? "")) {
                from.append(new Option(`${button.dataset.name} (${button.dataset.code})`, button.dataset.id));
            }
        }
        for (const name of extraFields) {
            fields[name].checked = false;
        }
        summary.hidden = true;
    }

    from.addEventListener("change", () => {
        const fields = fieldsInUse;
        before ??= settingValues(fields);
        const data = source();
        if (data) {
            fillSettings(fields, data);
        } else {
            SETTINGS.forEach(([name, , kind], index) => {
                fields[name][kind === "check" ? "checked" : "value"] = before[index];
            });
        }
        const now = settingValues(fields);
        const changed = SETTINGS.filter((setting, index) => now[index] !== before[index])
            .map(([name]) => labels[name]);
        summary.textContent = !data ? "" : changed.length
            ? `바뀐 설정 ${changed.length}개: ${changed.join(", ")}. 저장해야 적용됩니다.`
            : "바뀐 설정이 없습니다.";
        summary.hidden = !data;
    });

    async function copyOne(path, target, transform = value => value) {
        const value = await request(`${encodeURIComponent(from.value)}/${path}`);
        await request(`${encodeURIComponent(target)}/${path}`, { method: "PUT", json: transform(value) });
    }

    async function copyExtras(target, fields) {
        if (!from.value || !target) {
            return;
        }
        if (fields.copyPoints.checked) {
            await copyOne("points", target);
        }
        if (fields.copyWriteTexts.checked) {
            await copyOne("write-texts", target);
        }
        if (fields.copySkinOptions.checked && fields.skin.value === source()?.skin) {
            await copyOne("skin-options", target, view => ({
                values: Object.fromEntries(view.options.map(option => [option.name, option.value]))
            }));
        }
        if (fields.copyAcl.checked) {
            const acl = window.adminApi.client("../api/admin/acl/BOARD");
            const matrix = await acl(encodeURIComponent(from.value));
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
            fields.sortOrder.value = data.sortOrder;
            fields.active.checked = data.active === "true";
            fillSettings(fields, data);
        }
        copy.reset(fields, data?.id ?? null);
    },
    async save(id, fields) {
        const saved = await request(id ? encodeURIComponent(id) : "", {
            method: id ? "PUT" : "POST",
            json: {
                groupId: fields.groupId.value, code: fields.code.value, name: fields.name.value,
                description: fields.description.value, pageRows: fields.pageRows.value,
                deletedCommentDisplay: fields.deletedCommentDisplay.value, sortOrder: fields.sortOrder.value,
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
                listUnderPost: fields.listUnderPost.checked,
                commentPhotos: fields.commentPhotos.checked, commentVideos: fields.commentVideos.checked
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
