package com.javaboard.controller.admin.system;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The system status screen lists this server's memory queues, scheduled jobs (by their {@code JobLabel}) and gauges,
 * for administrators with the menu only. Usernames start with "sys-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SystemStatusTest extends WebIntegrationTest {

    private static final String PASSWORD = "System!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("sys-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("sys-plain-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
    }

    @Test
    void administratorsSeeQueuesJobsAndGauges() throws Exception {
        var response = send(request("/admin/system-status", "sys-admin", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("시스템 상태", "메모리에 모았다가 저장하는 것", "예약 작업", "지금 바쁜 정도")
                .contains("글 조회수", "배너 노출·클릭", "팝업 노출·클릭·닫기", "하루 방문자 수", "User-Agent 통계",
                        "404 횟수(주소별)", "검색 기록·검색어 집계")
                .contains("글 조회수 쓰기", "ArticleViews.tick", "1초마다", "다음 달 파티션 미리 만들기", "cron 0 0 3 * * *")
                .contains("DB 연결", "2개는 연결을 이미 쓰는 요청의 몫으로 남겨 둡니다.", "썸네일 만들기", "두 글자 검색 (pg_bigm)", "설치 안 됨, 설정 꺼짐 (검색어 3글자 이상)");
    }

    @Test
    void administratorsWithoutTheMenuAndMembersCannotOpenIt() throws Exception {
        assertThat(send(request("/admin/system-status", "sys-plain-admin", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET()).statusCode()).isNotEqualTo(200);
        assertThat(send(request("/admin/system-status").setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET())
                .statusCode()).isNotEqualTo(200);
    }
}
