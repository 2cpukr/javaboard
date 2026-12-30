package com.javaboard.dto.app;

import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.giveaway.GiveawayForm;
import com.javaboard.dto.poll.PollForm;
import io.swagger.v3.oas.annotations.media.Schema;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * A post from the app: the web form's fields (checked as {@link ArticleForm} is); new files come as the
 * {@code files} parts of a multipart request, {@code removeFiles} takes attachments off on edit. {@code content} is
 * plain text; on a web editor board the site makes its paragraphs, unless the app sends the editor's document
 * ({@code contentDoc}, checked like the web editor's).
 */
@Schema(description = "앱 글쓰기·수정 요청")
public record AppArticleRequest(
        @Schema(description = "제목(한 줄, 200자 이하)") String title,
        @Schema(description = "본문(일반 텍스트, 사이트 설정 article.max_content_length 이하, 기본 20,000자). 편집기 게시판에서 contentDoc을 보내면 그 문서의 글자") String content,
        @Schema(description = "편집기 게시판의 본문 문서(웹 편집기와 같은 JSON). 이미지는 POST /api/v1/boards/{code}/images가 준 id로 넣음. "
                + "비우면 content의 문단으로 만듦. 편집기를 쓰지 않는 게시판은 무시") String contentDoc,
        @Schema(description = "비밀글(작성자가 고를 수 있는 게시판에서만). 수정에서 비우면 그대로 둠") Boolean secret,
        @Schema(description = "공지(게시판 관리자, 첫 글에서만). 수정에서 비우면 그대로 둠") Boolean notice,
        @Schema(description = "게시판 스킨의 칸(예: price)") Map<String, String> extras,
        @Schema(description = "수정할 때 뗄 첨부 파일 id") List<Long> removeFiles,
        @Schema(description = "새 글·답글과 함께 만들 투표(없으면 비움, 올린 뒤에는 넣을 수 없음). title, startsAt·endsAt(yyyy-MM-ddTHH:mm, "
                + "서비스 시간대, 시작이 비면 지금), options(2~10개), multiple, maxChoices, resultVisibility. 수정에서는 무시") PollForm poll,
        @Schema(description = "새 글·답글과 함께 만들 추첨(없으면 비움, 올린 뒤에는 넣을 수 없음). method(FIRST_COME|RANDOM|LADDER), "
                + "winners(사다리는 참가 인원 2~10), ladderResults(사다리만, 한 줄에 하나씩, 모자란 자리는 꽝), startsAt·endsAt(yyyy-MM-ddTHH:mm, "
                + "서비스 시간대, 시작이 비면 지금), costPoints, 조건 minJoinDays·minPoints·minArticles·minComments 중 하나 이상(0은 조건 없음). "
                + "수정에서는 무시") GiveawayForm giveaway) {

    public ArticleForm toForm() {
        return toForm(List.of());
    }

    /** The web form with the new attachments sent with the post ({@code files} part of a multipart request). */
    public ArticleForm toForm(List<MultipartFile> files) {
        var form = new ArticleForm();
        form.setTitle(title);
        form.setContent(content);
        form.setContentDoc(contentDoc);
        form.setSecret(Boolean.TRUE.equals(secret));
        form.setNotice(Boolean.TRUE.equals(notice));
        form.leaveUnsaid(notice == null, secret == null);
        form.setExtras(extras);
        form.setFiles(files);
        form.setPoll(poll);
        form.setGiveaway(giveaway);
        form.setRemoveFiles(removeFiles == null ? List.of() : removeFiles);
        return form;
    }
}
