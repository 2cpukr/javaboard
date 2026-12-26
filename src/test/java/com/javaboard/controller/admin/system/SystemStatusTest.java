package com.javaboard.controller.admin.system;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The system status screen lists this server's memory queues, scheduled jobs (by their {@code JobLabel}) and gauges,
 * for administrators with the menu only. Usernames start with "sys-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SystemStatusTest extends WebIntegrationTest {

    private static final String PASSWORD = "System!pass1";

    @BeforeAll
    void seed() {
        menuAdmin("sys-admin", PASSWORD);
    }

    @Test
    void administratorsSeeQueuesJobsAndGauges() throws Exception {
        var response = send(request("/admin/system-status", "sys-admin", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("시스템 상태", "메모리에 모았다가 저장하는 것", "예약 작업", "지금 바쁜 정도")
                .contains("글 조회수", "배너 노출·클릭", "팝업 노출·클릭·닫기", "하루 방문자 수", "User-Agent 통계",
                        "404·403 횟수(주소별)", "검색 기록·검색어 집계")
                .contains("글 조회수 쓰기", "ArticleViews.tick", "1초마다", "다음 달 파티션 미리 만들기", "cron 0 0 3 * * *")
                .contains("DB 연결", "2개는 연결을 이미 쓰는 요청의 몫으로 남겨 둡니다.", "썸네일 만들기", "두 글자 검색 (pg_bigm)", "설치 안 됨, 설정 꺼짐 (3글자 이상인 낱말 필요)");
    }
}
