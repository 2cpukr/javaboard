package com.javaboard.dto.app;

import com.javaboard.dto.message.MessagePhotoView;
import com.javaboard.dto.message.MessageView;
import com.javaboard.service.app.AppApi;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** One opened message for the app, with what the member may do with it. */
@Schema(description = "쪽지 한 통")
public record AppMessageView(
        Long id,
        @Schema(description = "inbox(받은 쪽지) 또는 sent(보낸 쪽지)") String box,
        @Schema(description = "상대 이름(탈퇴했으면 \"탈퇴한 회원\")") String counterpart,
        @Schema(description = "상대 닉네임, 답장·차단에 씀(탈퇴했으면 null)") String counterpartNickname,
        String title, String content, String sentAt,
        @Schema(description = "받는 사람이 읽은 때, 안 읽었으면 null") String readAt,
        @Schema(description = "내가 상대를 차단함") boolean counterpartBlocked,
        @Schema(description = "나에게 보낸 쪽지") boolean toSelf,
        @Schema(description = "답장할 수 있음(받은 쪽지, 상대가 있고 차단하지 않음)") boolean canAnswer,
        @Schema(description = "보관함에 보관함(보관 기간이 지나도 지우지 않음)") boolean kept,
        @Schema(description = "사이트가 보낸 쪽지(상대는 사이트 이름, 답장·차단·신고 없음)") boolean fromSite,
        @Schema(description = "지금 상대를 차단할 수 있음(차단 조건을 채움, 관리자·나 자신·이미 차단한 회원이 아님)") boolean blockable,
        @Schema(description = "신고할 수 있는 쪽지(사이트가 쪽지 신고를 쓰고, 다른 회원에게 받은 쪽지). 이미 신고했는지는 신고 화면 정보의 reported")
        boolean reportable,
        @Schema(description = "사이트가 보낸 소식의 웹 화면 주소(로그인 없이 열림, 마케팅이면 수신거부 버튼이 있음), 없으면 null") String mailingUrl,
        @Schema(description = "mailingUrl이 공지 화면(수신거부 없음)") boolean notice,
        @Schema(description = "함께 온 사진, 없으면 빈 목록") List<MessagePhotoView> photos) {

    public static AppMessageView of(MessageView view, boolean reports, List<MessagePhotoView> photos) {
        return new AppMessageView(view.id(), view.box().path(), view.counterpart(), view.counterpartNickname(),
                view.title(), view.content(), view.sentAt(), view.readAt(), view.counterpartBlocked(), view.toSelf(),
                view.canAnswer(), view.kept(), view.fromSite(), view.blockable(),
                reports && view.received() && view.counterpartNickname() != null && !view.toSelf(),
                view.mailingUrl(), view.notice(),
                photos.stream().map(photo -> new MessagePhotoView(photo.id(), photo.name(), photo.size(), photo.width(),
                        photo.height(), AppApi.PREFIX + photo.url())).toList());
    }
}
