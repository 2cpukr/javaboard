package com.javaboard.service.boardfile;

import com.javaboard.domain.board.CategoryMode;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.SecretMode;
import com.javaboard.dto.board.BoardAdminView;
import com.javaboard.dto.board.BoardRequest;
import com.javaboard.dto.board.CategoryRequest;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.LatestSkins;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The settings of the board dialog as the settings file holds them: the fields of {@link BoardRequest} under their
 * names, without those that make the board itself ({@link #OWN}). A field an older file does not have stays as it is.
 */
@Component
public class BoardFileSettings {

    /** What a board keeps: where and what it is, whether it is open, and its categories (names are added, never taken). */
    static final List<String> OWN = List.of("groupId", "code", "name", "description", "active", "categories", "copy");

    /** The fields in the file, as administrators know them from the board dialog. */
    static final Map<String, String> LABELS = labels();

    private final JsonMapper json;
    private final BoardSkins skins;
    private final LatestSkins latestSkins;

    BoardFileSettings(JsonMapper json, BoardSkins skins, LatestSkins latestSkins) {
        this.json = json;
        this.skins = skins;
        this.latestSkins = latestSkins;
    }

    /** What the file holds of this board. */
    JsonNode of(BoardAdminView board) {
        ObjectNode all = json.valueToTree(request(board));
        all.retain(LABELS.keySet());
        return all;
    }

    /** The board as it is, with these settings instead of its own and these categories. */
    BoardRequest applied(BoardAdminView board, JsonNode settings, List<CategoryRequest> categories) {
        ObjectNode all = json.valueToTree(request(board));
        all.retain(Stream.concat(LABELS.keySet().stream(), OWN.stream()).toList());
        for (var field : LABELS.keySet()) {
            if (settings.hasNonNull(field)) {
                all.set(field, settings.get(field));
            }
        }
        all.set("categories", json.valueToTree(categories));
        return json.treeToValue(all, BoardRequest.class);
    }

    /** What differs, by label: the value of {@code board} now and that of {@code applied}, as the dialog names them. */
    Map<String, String[]> differences(BoardAdminView board, BoardRequest applied) {
        JsonNode now = json.valueToTree(request(board));
        JsonNode then = json.valueToTree(applied);
        var differences = new LinkedHashMap<String, String[]>();
        LABELS.forEach((field, label) -> {
            if (!now.get(field).equals(then.get(field))) {
                differences.put(label, new String[]{shown(field, now.get(field)), shown(field, then.get(field))});
            }
        });
        return differences;
    }

    private String shown(String field, JsonNode value) {
        if (value.isBoolean()) {
            return value.asBoolean() ? "예" : "아니요";
        }
        var text = value.asString();
        return switch (field) {
            case "skin" -> skins.of(text).label();
            case "latestSkin" -> latestSkins.of(text).label();
            case "secretMode" -> SecretMode.valueOf(text).label();
            case "listScope" -> ListScope.valueOf(text).label();
            case "attachmentImagePosition" -> ImagePosition.valueOf(text).label();
            case "contentEditor" -> ContentFormat.valueOf(text).label();
            case "categoryMode" -> CategoryMode.valueOf(text).label();
            case "deletedCommentDisplay" -> DeletedCommentDisplay.valueOf(text) == DeletedCommentDisplay.HIDE
                    ? "숨김" : "\"삭제된 댓글입니다.\" 표시";
            default -> text;
        };
    }

    private static BoardRequest request(BoardAdminView board) {
        var files = board.attachments();
        return new BoardRequest(board.groupId(), board.code(), board.name(), board.description(), board.pageRows(),
                board.deletedCommentDisplay(), board.active(), board.useRecommend(), board.useDisrecommend(),
                board.showVotesInList(), board.useReport(), board.usePoll(), board.useScrap(), board.secretMode(),
                board.listScope(), files.enabled(), files.maxCount(), board.attachmentMaxMb(), files.extensions(),
                files.imagesOnly(), files.imagePosition(), files.imageWidth(), files.originalView(),
                board.editor().format(), board.editorImageMaxMb(), board.newMark().hours(), board.skin(),
                board.latestSkin(), board.popular().enabled(), board.popular().minRecommends(),
                board.popular().minViews(), board.showGlobalNotices(), board.useGiveaway(), board.listUnderPost(),
                board.photoFilter(), board.findAds(), board.commentPhotos(), board.commentVideos(), board.secretCommentsShared(),
                board.secretPostsShared(), board.editLockComments(), board.deleteLockComments(), board.authorClosesComments(),
                board.closeCommentsFrom(), board.useCollection(), board.categoryMode(), null, null);
    }

    private static Map<String, String> labels() {
        var labels = new LinkedHashMap<String, String>();
        labels.put("skin", "스킨");
        labels.put("latestSkin", "최신글 스킨");
        labels.put("pageRows", "목록 글 수");
        labels.put("newMarkHours", "새 글 표시(시간)");
        labels.put("showGlobalNotices", "전체 공지 표시");
        labels.put("listScope", "목록 범위");
        labels.put("photoFilter", "사진 글만 보기");
        labels.put("popularEnabled", "인기글 선정");
        labels.put("popularMinRecommends", "인기글 추천 수");
        labels.put("popularMinViews", "인기글 조회 수");
        labels.put("categoryMode", "카테고리");
        labels.put("secretMode", "비밀글");
        labels.put("secretPostsShared", "비밀글을 댓글 단 회원도 봄");
        labels.put("secretCommentsShared", "비밀 댓글을 글쓴이와 답글 받는 사람도 봄");
        labels.put("editLockComments", "수정을 막는 댓글 수");
        labels.put("deleteLockComments", "삭제를 막는 댓글 수");
        labels.put("authorClosesComments", "글쓴이가 댓글 닫기");
        labels.put("closeCommentsFrom", "글쓴이가 닫을 수 있는 댓글 수");
        labels.put("contentEditor", "본문 입력 방식");
        labels.put("editorImageMaxMb", "편집기 이미지 최대 크기(MB)");
        labels.put("usePoll", "투표 사용");
        labels.put("useGiveaway", "추첨 사용");
        labels.put("useAttachment", "첨부 사용");
        labels.put("attachmentMaxCount", "글당 파일 수");
        labels.put("attachmentMaxMb", "파일당 최대 크기(MB)");
        labels.put("attachmentExtensions", "허용 확장자");
        labels.put("attachmentImagesOnly", "이미지만 첨부");
        labels.put("attachmentImagePosition", "이미지 표시 위치");
        labels.put("attachmentImageWidth", "이미지 최대 너비(px)");
        labels.put("attachmentOriginalView", "원본 보기 허용");
        labels.put("useRecommend", "추천 사용");
        labels.put("useDisrecommend", "비추천 사용");
        labels.put("showVotesInList", "글 목록에 추천 수 표시");
        labels.put("useScrap", "스크랩 가능");
        labels.put("useCollection", "내 글 모음에 넣기 허용");
        labels.put("useReport", "신고 사용");
        labels.put("findAds", "AI로 광고 글 찾기");
        labels.put("listUnderPost", "글 아래 목록");
        labels.put("deletedCommentDisplay", "삭제된 댓글 표시");
        labels.put("commentPhotos", "댓글에 사진");
        labels.put("commentVideos", "댓글에 동영상 링크");
        return Collections.unmodifiableMap(labels);
    }
}
