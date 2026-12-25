package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** What the app's message form starts with, and its limits. */
@Schema(description = "쪽지 쓰기 화면 값")
public record AppMessageCompose(
        @Schema(description = "받는 사람 닉네임(to나 toKey를 줬을 때)") List<String> recipients,
        @Schema(description = "제목(reply를 줬을 때 \"Re: 원래 제목\")") String title,
        @Schema(description = "한 번에 보낼 수 있는 사람 수") int maxRecipients,
        @Schema(description = "24시간 동안 보낼 수 있는 쪽지 수(받는 사람마다 1통; 새 회원은 작성 제한으로 더 적을 수 있음)") int dailyLimit,
        @Schema(description = "보내기 버튼 아래 안내 문구(사이트 설정 message.compose_notice), 빈 문자열이면 보이지 않음",
                example = "쪽지 내용은 암호화되어 저장되지 않습니다. 주민등록번호·계좌·비밀번호 같은 민감한 정보는 쓰지 마세요.")
        String notice,
        @Schema(description = "최근 쪽지를 주고받은 회원의 닉네임, 새것부터 최대 5명(지금 쪽지를 받을 수 있는 회원만; 답장이면 빈 목록)")
        List<String> recent,
        @Schema(description = "답장할 쪽지의 내용. 쓰는 사람이 고르면 답장 아래에 그대로 붙임(빈 줄로 시작), 없으면 빈 문자열") String quote,
        @Schema(description = "쪽지 한 통에 붙일 수 있는 사진 수(PNG·JPEG·GIF·WebP), 0이면 사진을 붙일 수 없음") int photoMax,
        @Schema(description = "사진 한 장의 최대 크기(바이트)") long photoMaxBytes) {
}
