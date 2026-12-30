package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * What the app reads when it starts (always answered, even during maintenance).
 *
 * @param updateRequired the version in {@code X-App-Version} is older than {@code minVersion}, both of the
 *                       platform in {@code X-App-Platform}: only offer the update
 * @param updateAvailable it is older than {@code latestVersion}: suggest the update
 * @param socialProviders the SNS sign-ins enabled now, in the web's order
 */
@Schema(description = "앱 시작 정보: 버전, 점검, 약관 주소")
public record AppInfoView(
        @Schema(description = "보낸 플랫폼의 최소 버전(없으면 null)") String minVersion,
        @Schema(description = "보낸 플랫폼의 최신 버전(없으면 null)") String latestVersion,
        @Schema(description = "보낸 버전이 최소 버전보다 낮음: 강제 업데이트") boolean updateRequired,
        @Schema(description = "보낸 버전이 최신 버전보다 낮음: 업데이트 권장") boolean updateAvailable,
        @Schema(description = "점검 중") boolean maintenance,
        @Schema(description = "점검 안내문(점검 중일 때)") String maintenanceMessage,
        @Schema(description = "안드로이드 업데이트 주소") String androidStoreUrl,
        @Schema(description = "iOS 업데이트 주소") String iosStoreUrl,
        @Schema(description = "이용약관 웹 주소(사이트 기준 경로)", example = "/legal/terms") String termsUrl,
        @Schema(description = "개인정보처리방침 웹 주소(사이트 기준 경로)", example = "/legal/privacy") String privacyUrl,
        @Schema(description = "쓸 수 있는 SNS(로그인·가입 화면 위쪽 버튼), 없으면 빈 목록") List<AppSocialProviderView> socialProviders,
        @Schema(description = "SNS 로그인을 마친 브라우저가 여는 앱 주소", example = "javaboard://auth") String signInCallback,
        @Schema(description = "아이디·비밀번호 찾기를 쓸 수 있음(메일 설정됨)") boolean accountRecovery,
        @Schema(description = "글 본문(content) 최대 글자 수(사이트 설정 article.max_content_length)", example = "20000")
        int maxContentLength,
        @Schema(description = "댓글 최대 글자 수(사이트 설정 comment.max_length, 줄바꿈은 1자)", example = "2000")
        int maxCommentLength,
        @Schema(description = "쪽지 내용 최대 글자 수(사이트 설정 message.max_length, 줄바꿈은 1자)", example = "1000")
        int maxMessageLength,
        @Schema(description = "검색어의 낱말 가운데 하나는 이 글자 수 이상이어야 함(3, 관리자가 두 글자 검색 search.bigram_enabled를 켜고 DB가 준비되면 2; 모두 짧으면 400)",
                example = "3") int minSearchWordLength,
        @Schema(description = "사이트 주소(공유 링크용, 경로 없음; 관리자 메일 설정의 사이트 주소), 없으면 null — 앱이 접속한 서버 주소를 씀",
                example = "https://example.com") String siteUrl,
        @Schema(description = "글 공유 경로(siteUrl 뒤에 붙임, 미리보기 지원)", example = "/boards/{code}/{id}") String sharePath,
        @Schema(description = "비밀번호 칸에 눈 아이콘(입력한 비밀번호 보기)을 둠(사이트 설정 login.password_reveal, 기본 true)")
        boolean passwordReveal,
        @Schema(description = "닉네임 최대 글자 수(사이트 설정 member.nickname_max_length, 기본 30, 최소는 2)", example = "30")
        int maxNicknameLength,
        @Schema(description = "켜진 미니 게임이 있음(GET /api/v1/games): 앱이 첫 화면에 게임 버튼을 둠") boolean miniGames,
        @Schema(description = "출석체크가 켜져 있음(GET /api/v1/attendance): 앱이 첫 화면에 출석체크 버튼을 둠") boolean attendance,
        @Schema(description = "포인트 선물하기가 켜져 있음(GET /api/v1/me/points/gift): 앱이 이름 메뉴·내 포인트에 선물하기를 둠") boolean pointGift,
        @Schema(description = "회원 차단이 켜져 있음: 꺼지면 앱이 차단하기를 묻지 않고 숨김(이미 차단한 회원은 풀 수 있음)") boolean memberBlocks,
        @Schema(description = "앱이 구글 애널리틱스로 화면을 보냄(사이트 설정 analytics.app_enabled, 기본 false). false면 아무것도 보내지 않음") boolean analytics,
        @Schema(description = "지금은 읽기만 할 수 있음(관리자 이용 제한): 앱이 첫 화면에 알림. 글쓰기 등은 403") boolean readOnly,
        @Schema(description = "읽기만 할 수 있는 까닭과 언제까지인지(readOnly일 때, 관리자가 적지 않았으면 null)",
                example = "서버를 옮기고 있습니다. 1월 10일 오후 6시까지 (예정)") String readOnlyReason) {
}
