package com.javaboard.service.dbtable;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.stream.Collectors;

/** Javaboard's own tables. A table added by a migration needs its line here ({@code DbTableAdminTest}). */
@Component
class CoreTableDescriptions implements TableDescriptions {

    private static final String TABLES = """
            users=회원 계정
            user_profiles=회원 프로필
            member_bios=자기소개와 서명
            user_oauth_accounts=SNS 로그인 연결
            user_consents=약관 동의
            user_groups=회원그룹
            user_group_members=회원그룹에 든 회원
            email_verifications=이메일 인증
            member_suspensions=회원 차단 내역
            member_levels=회원 레벨
            member_levels_before=레벨 변경 전의 회원 레벨
            member_level_changes=최고 레벨 변경
            member_level_change_items=최고 레벨 변경으로 바뀐 것
            member_rankings=회원순위
            member_ranking_periods=회원순위를 낸 기간
            attendance_checks=출석체크
            minigame_plays=미니 게임을 한 횟수와 게임 순위에 쓰는 그날 점수
            sutda_rounds=섯다에서 아직 고르지 않은 판
            daily_votes=A vs B
            daily_vote_candidates=A vs B에 회원이 올린 vs
            daily_vote_photos=A vs B 사진
            daily_vote_questions=A vs B에 미리 넣어 둔 질문
            daily_vote_marks=vs를 추천하거나 신고한 회원
            daily_vote_ballots=오늘 투표한 회원
            point_histories=포인트 내역
            point_once=한 번만 주고받는 포인트
            app_sessions=앱 로그인
            app_sign_in_codes=앱의 SNS 로그인 코드
            spring_session=로그인 세션
            spring_session_attributes=로그인 세션 값
            boards=게시판
            board_groups=게시판 그룹
            board_list_choices=회원이 켜 둔 목록의 체크 버튼
            market_deleted_sales=회원이 지운 중고장터 글의 수
            board_categories=게시판 카테고리
            board_point_settings=게시판 포인트 설정
            articles=게시글
            article_comments=댓글
            article_votes=추천·비추천
            article_attachments=첨부 파일
            article_scraps=스크랩
            article_moves=옮긴 글의 예전 주소
            board_reports=신고
            comment_images=댓글 사진
            editor_images=본문 사진
            popular_articles=인기글
            polls=투표
            poll_options=투표 항목
            poll_votes=투표한 회원
            poll_vote_options=회원이 고른 투표 항목
            giveaways=추첨
            giveaway_entries=추첨 신청
            guest_inquiry_keys=상담 문의 비밀번호
            attachment_downloads=다운로드 기록
            upload_usage=업로드 사용량
            thumbnail_jobs=작은 사진 만들기 대기
            messages=쪽지
            message_photos=쪽지 사진
            message_blocks=회원이 차단한 회원
            notifications=알림
            notification_channel_settings=알림 받는 방법
            notification_group_offs=회원이 끈 알림 종류
            marketing_campaigns=마케팅·공지 발송
            marketing_failures=발송하지 못한 회원
            outbox_jobs=메일·푸시·링크 요약 대기
            link_summaries=글에 올라온 링크의 AI 요약
            post_links=오늘의 링크에 나오는, 어느 글에 있는 링크인지
            link_details=해외 링크의 "한국어로 자세히 보기"
            link_summary_removals=글쓴이가 자기 글에서 지운 링크 요약
            ad_check_days=날짜마다 AI에게 광고인지 물은 글과 댓글 수
            ad_check_waiting=AI가 아직 못 봐서 나중에 볼 글과 댓글
            answer_boards=AI 답 보기를 쓰는 게시판과 볼 사람
            answer_uses=회원마다 그날 AI 답을 본 횟수
            post_vectors=AI 답 보기가 뜻으로 찾는 글의 벡터(pgvector가 있을 때)
            ai_usage_days=날짜와 AI마다 부른 횟수·토큰·추정 비용
            mail_request_logs=메일 요청 기록
            mail_service_usage=메일 서비스마다 오늘 보낸 수
            post_collections=내 모음
            post_collection_items=내 모음에 담은 글
            post_collection_images=모음 사진
            post_collection_old_addresses=모음의 예전 주소
            post_collection_visit_stats=모음 방문 통계
            site_collections=모음
            site_collection_managers=모음 관리자
            site_collection_takedowns=모음 글 내리기 요청
            site_settings=사이트 설정
            site_setting_groups=사이트 설정 그룹
            policy_versions=약관·방침
            policy_drafts=약관·방침 초안
            banners=배너
            banner_groups=배너 그룹
            banner_group_slots=배너 그룹이 기기마다 나오는 위치
            banner_group_banners=배너 그룹마다 들어 있는 배너
            banner_daily_stats=배너 통계
            deleted_banners=삭제한 배너
            site_logos=기간마다 바뀌는 로고
            site_decorations=명절 장식
            popups=팝업
            popup_images=팝업 사진
            popup_daily_stats=팝업 통계
            visit_logs=방문 기록
            daily_visit_stats=방문 통계
            current_visitors=현재 접속자
            user_agent_daily_stats=User-Agent 통계
            google_analytics_connections=구글 애널리틱스에 연결한 구글 계정
            user_agent_ip_stats=User-Agent별 IP
            app_daily_traffic=앱 트래픽과 방문자
            app_daily_screens=앱에서 본 화면
            app_visit_logs=앱 방문 기록
            search_logs=검색 기록
            daily_search_stats=검색 통계
            admin_users=관리자
            admin_menu_groups=관리자 메뉴 그룹
            admin_menu_positions=관리자 메뉴 순서
            admin_menu_pins=관리자마다 늘 펼쳐 두는 메뉴 그룹
            acl_policies=권한 규칙
            admin_alerts=관리자 알림
            emergency_alert_sends=긴급 알림 발송
            emergency_recipients=긴급 알림 받는 사람
            admin_audit_logs=관리자 감사 로그
            member_audit_logs=회원 감사 로그
            board_audit_logs=게시판 감사 로그
            security_audit_logs=보안 로그
            error_logs=오류 기록
            not_found_logs=404·403 기록
            attack_logs=공격 시도 기록
            slow_query_logs=느린 쿼리 기록
            rate_limit_logs=스로틀링 기록
            job_runs=정기 작업 결과
            access_blocks=IP·봇 차단
            request_keys=두 번 처리하지 않을 요청
            mcp_clients=연결한 AI 앱
            mcp_auth_codes=AI 앱 연결 코드
            mcp_usage=AI 연결 통계
            flyway_schema_history=DB 업데이트 기록
            """;

    @Override
    public Map<String, String> descriptions() {
        return TABLES.lines().map(line -> line.split("=", 2)).collect(Collectors.toMap(pair -> pair[0], pair -> pair[1]));
    }
}
