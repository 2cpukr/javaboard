package com.javaboard.dto.app;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.javaboard.dto.attachment.PostAttachments;
import com.javaboard.dto.board.ArticleComments;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.dto.board.ArticleVotes;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.OwnPost;
import com.javaboard.dto.board.PostNotice;
import com.javaboard.dto.giveaway.GiveawayView;
import com.javaboard.dto.poll.PollView;
import com.javaboard.service.report.AiHeldPosts;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * One post as the app shows it. {@code article.contentHtml} is the HTML the site made for a web editor post (safe to
 * show); a text post has only {@code article.content}. {@code votes}, {@code scrapped}, {@code poll} and {@code giveaway} are
 * {@code null} where the board or the post has none, as on the web page.
 */
@Schema(description = "글 보기: 글, 내 권한, 댓글, 첨부 파일, 추천, 스크랩, 투표, 추첨")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AppArticleView(ArticleView article, BoardPermissions permissions, ArticleComments comments,
                             PostAttachments attachments,
                             @Schema(description = "추천·비추천(게시판이 쓰지 않으면 null): 쓰는 종류, 수, 내 추천(mine), 추천할 수 있는지")
                             ArticleVotes votes,
                             @Schema(description = "내가 스크랩했는지(스크랩할 수 없으면 null)") Boolean scrapped,
                             @Schema(description = "투표(없으면 null)") PollView poll,
                             @Schema(description = "추첨 신청(없거나 게시판이 쓰지 않으면 null)") GiveawayView giveaway,
                             @Schema(description = "게시판 스킨의 글 상태(없으면 빈 값): 질문답변 question{reward, chosenId, asker, "
                                     + "feePercent, payout, note(마지막 날이나 기간 지남), overReward(기간이 지나 못 받는 포인트), "
                                     + "chooseNote(채택 전에 알릴 말)}, 중고장터 trade{status(RELISTED는 끌어 올려서 닫힌 글), seller, counted(seller-counts로 판매 기록을 볼 수 있는지), relist, closingQuestion(완료·미판매로 끝내기 전에 물을 말)}, 구인 job{deadline, closed, expired, poster}")
                             Map<String, Object> skin,
                             @Schema(description = "게시판 안내문(쓰지 않으면 null): 글 위(top)·아래(bottom)에 보일지와 글자 조각 parts[{text, href}], "
                                     + "href가 있으면 링크. 웹편집기로 쓴 안내문이면 html(사이트가 만든 본문 HTML)도 있고 아니면 null")
                             PostNotice postNotice,
                             @Schema(description = "내가 아직 댓글을 쓸 수 없으면 까닭과 언제부터인지(쓸 수 있으면 null)") AppWait commentWait,
                             @Schema(description = "구글 애널리틱스에 보낼 화면 이름: 글 제목, 사이트가 제목을 보내지 않으면 게시판 이름. "
                                     + "없으면(비밀글, 내 문의, 앱의 애널리틱스를 끔) 이 화면을 보내지 않음")
                             String analyticsTitle,
                             @Schema(description = "내 글이면 할 수 있는 것(남의 글이면 null)") OwnPost own,
                             @Schema(description = "AI가 광고로 보고 비밀글로 바꾼 내 글이면(아니면 null): CLOSED 바꿈(\"광고가 아닙니다\"를 보낼 수 있음), "
                                     + "OBJECTED 광고가 아니라고 알림, CONFIRMED 관리자가 광고로 확인함")
                             AiHeldPosts.Note heldAd) {
}
