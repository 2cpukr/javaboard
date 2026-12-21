"use strict";

const request = window.adminApi.client("../api/admin/boards");

window.adminDialogs.editor({
    dialog: document.querySelector("#board-dialog"),
    title: document.querySelector("#board-title"),
    titles: { create: "게시판 만들기", edit: "게시판 수정" },
    createButton: "#open-create",
    editButtons: ".edit-board",
    errors: document.querySelector("#board-errors"),
    submit: document.querySelector("#board-submit"),
    labels: {
        groupId: "게시판 그룹", code: "코드", name: "이름", description: "설명", pageRows: "목록 글 수",
        deletedCommentDisplay: "삭제된 댓글 표시", sortOrder: "정렬 순서", active: "활성",
        useRecommend: "추천 사용", useDisrecommend: "비추천 사용", showVotesInList: "글 목록에 추천 수 표시", useReport: "신고 사용", usePoll: "투표 사용", useGiveaway: "나눔 신청 사용", listUnderPost: "글 아래 목록", commentPhotos: "댓글에 사진", commentVideos: "댓글에 동영상 링크", useScrap: "스크랩 가능", secretMode: "비밀글", listScope: "목록 범위",
        useAttachment: "첨부 사용", attachmentMaxCount: "글당 파일 수", attachmentMaxMb: "파일당 최대 크기",
        attachmentExtensions: "허용 확장자", attachmentImagesOnly: "이미지만 첨부", attachmentImagePosition: "이미지 표시 위치",
        attachmentImageWidth: "이미지 최대 너비", attachmentOriginalView: "원본 보기 허용",
        contentEditor: "본문 입력 방식", editorImageMaxMb: "편집기 이미지 최대 크기", newMarkHours: "새 글 표시", skin: "스킨", latestSkin: "최신글 스킨",
        popularEnabled: "인기글 선정", popularMinRecommends: "인기글 추천 수", popularMinViews: "인기글 조회 수", popularMinimums: "인기글 기준", showGlobalNotices: "전체 공지"
    },
    readonlyWhenEditing: ["code"],
    fill(fields, data) {
        if (data) {
            fields.groupId.value = data.groupId;
            fields.code.value = data.code;
            fields.name.value = data.name;
            fields.description.value = data.description ?? "";
            fields.pageRows.value = data.pageRows;
            fields.deletedCommentDisplay.value = data.commentDisplay;
            fields.sortOrder.value = data.sortOrder;
            fields.active.checked = data.active === "true";
            fields.useRecommend.checked = data.useRecommend === "true";
            fields.useDisrecommend.checked = data.useDisrecommend === "true";
            fields.showVotesInList.checked = data.showVotesInList === "true";
            fields.useReport.checked = data.useReport === "true";
            fields.usePoll.checked = data.usePoll === "true";
            fields.useGiveaway.checked = data.useGiveaway === "true";
            fields.listUnderPost.checked = data.listUnderPost === "true";
            fields.commentPhotos.checked = data.commentPhotos === "true";
            fields.commentVideos.checked = data.commentVideos === "true";
            fields.useScrap.checked = data.useScrap === "true";
            fields.secretMode.value = data.secretMode;
            fields.listScope.value = data.listScope;
            fields.useAttachment.checked = data.useAttachment === "true";
            fields.attachmentMaxCount.value = data.attachmentMaxCount;
            fields.attachmentMaxMb.value = data.attachmentMaxMb;
            fields.attachmentExtensions.value = data.attachmentExtensions ?? "";
            fields.attachmentImagesOnly.checked = data.attachmentImagesOnly === "true";
            fields.attachmentImagePosition.value = data.attachmentImagePosition;
            fields.attachmentImageWidth.value = data.attachmentImageWidth;
            fields.attachmentOriginalView.checked = data.attachmentOriginalView === "true";
            fields.contentEditor.value = data.contentEditor;
            fields.editorImageMaxMb.value = data.editorImageMaxMb;
            fields.newMarkHours.value = data.newMarkHours;
            fields.skin.value = data.skin;
            fields.latestSkin.value = data.latestSkin;
            fields.popularEnabled.checked = data.popularEnabled === "true";
            fields.popularMinRecommends.value = data.popularMinRecommends;
            fields.popularMinViews.value = data.popularMinViews;
            fields.showGlobalNotices.value = data.showGlobalNotices === "false" ? "false" : "true";
        }
    },
    save: (id, fields) => request(id ? encodeURIComponent(id) : "", {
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
    }),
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
