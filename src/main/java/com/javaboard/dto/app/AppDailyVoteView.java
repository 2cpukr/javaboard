package com.javaboard.dto.app;

import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.minigame.vote.DailyVotePage;
import com.javaboard.service.minigame.vote.DailyVoteQueryService;
import com.javaboard.service.posting.PostingWait;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The daily vote as the app shows it: the web's page ({@link DailyVotePage}) without what only administrators have. */
@Schema(description = "A vs B: 지금 걸린 vs, 올라온 vs(한 쪽 10개), 지난 vs, 설명")
public record AppDailyVoteView(
        Today today,
        @Schema(description = "올라온 vs(추천 많은 순서) 또는 missed=true면 미진행. rank 순위(닫힌 것은 0), recommended 내가 추천함, next 다음에 걸릴 vs, "
                + "photos[{id, side, width, height}], editable 고칠 수 있는 내 vs, edits 고친 횟수(추천·신고할 때 seen으로 보냄), closed 비밀로 닫힘, "
                + "day 미진행만 올린 날")
        List<DailyVotePage.Row> candidates,
        @Schema(description = "지난 vs. winner 이긴 쪽(같거나 아무도 안 골랐으면 null), percent 이긴 쪽의 몫, closed면 a, b가 null일 수 있음")
        List<DailyVotePage.Past> past,
        @Schema(description = "지난 vs가 더 있음(past=all로 더 받음)") boolean morePast,
        @Schema(description = "설명 문장") List<String> rules,
        @Schema(description = "올라온 vs를 신고하기 전에 물을 말") String askReport,
        @Schema(description = "사진 한 장의 최대 크기(바이트)") long photoMaxBytes,
        boolean missed, int page, int pages,
        @Schema(description = "아직 vs를 올릴 수 없으면 까닭과 언제부터인지(올릴 수 있거나 로그인하지 않았으면 null)") AppWait putUpWait) {

    @Schema(description = "지금 걸린 vs. done이 false면 아직 고르지 않은 것이라 결과(total, percentA, percentB)는 null")
    public record Today(Long id, @Schema(example = "12월 28일 ~ 1월 3일") String term, String a, String b, boolean done, VoteChoice mine,
                        Integer total, Integer percentA, Integer percentB,
                        @Schema(description = "올린 회원(처음부터 있던 질문이면 null)") String author,
                        @Schema(description = "신고할 때 쓰는 번호(신고할 수 없으면 null)") Long candidateId,
                        @Schema(description = "신고하기 전에 물을 말") String askReport,
                        List<DailyVotePage.Photo> photos, @Schema(description = "비밀로 닫힘: a, b가 null이면 볼 수 없음") boolean closed) {
    }

    /** {@code wait}: why the member may not put one up yet, or {@code null}. */
    public static AppDailyVoteView of(DailyVoteQueryService.View view, PostingWait wait) {
        var page = view.page();
        var now = page.today();
        // As on the web's page, how it stands is told only to who has voted.
        boolean result = now.done() && now.a() != null;
        return new AppDailyVoteView(new Today(now.id(), now.term(), now.a(), now.b(), now.done(), now.mine(),
                result ? now.total() : null, result ? now.percentA() : null, result ? now.percentB() : null, now.author(), now.candidateId(),
                now.candidateId() == null ? null : page.askReport(true), now.photos(), now.closed()),
                page.candidates(), page.past(), page.morePast(), page.rules(), page.askReport(false), page.photoMaxBytes(), page.missed(),
                view.nav().current(), view.nav().total(), AppWait.of(wait));
    }
}
