package com.javaboard.controller.site;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The point policy page (/legal/points) and its footer link exist only while points are on, and say what the
 * current settings give and take: everyday points, each board the viewer may see, attendance. Usernames start with
 * "ppol-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PointPolicyPageTest extends BoardWebTest {

    private static final String ADMIN = "ppol-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private static final java.util.List<String> SETTINGS = java.util.List.of(
            "point.enabled", "point.login", "point.message_send", "point.expire_days", "point.comment_article_days",
            "attendance.enabled", "attendance.mode", "minigame.snail.enabled", "minigame.sutda.enabled", "minigame.comment_bot.enabled");

    private final java.util.Map<String, String> saved = new java.util.HashMap<>();
    private Board open;
    private Board hidden;

    @BeforeAll
    void seed() {
        SETTINGS.forEach(key -> saved.put(key, jdbcTemplate.queryForObject(
                "SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, key)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        open = board(openGroup("ppol_open", "정책 그룹"), "ppol_free", "정책 자유", true);
        var closed = groupRepository.save(new BoardGroup("ppol_staff", "운영 그룹", 0, true));
        allow("BOARD_GROUP", closed.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "9");
        hidden = board(closed, "ppol_staff", "운영진 비밀 게시판", true);
        rules(open, "{\"enabled\":true,\"write\":10,\"read\":-2,\"comment\":1,\"articleDelete\":-10,\"commentDelete\":0,\"recommended\":3}");
        rules(hidden, "{\"enabled\":true,\"write\":5,\"read\":0,\"comment\":0,\"articleDelete\":0,\"commentDelete\":0,\"recommended\":0}");
    }

    private void rules(Board board, String body) {
        try {
            assertThat(sendJson("PUT", "/api/admin/boards/" + board.getId() + "/points", ADMIN, PASSWORD, body).statusCode())
                    .isEqualTo(200);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    @AfterEach
    void restore() {
        saved.forEach(this::set);
    }

    @Test
    void whilePointsAreOffThereIsNoPageAndNoLink() throws Exception {
        set("point.enabled", "false");
        var visitor = browser();
        assertThat(get(visitor, "/legal/points").statusCode()).isEqualTo(404);
        assertThat(page(visitor, "/legal/terms")).contains("이용약관").doesNotContain("포인트 정책");
    }

    @Test
    void theFooterLinksThePolicyMadeFromTheSettings() throws Exception {
        set("point.enabled", "true");
        set("point.login", "10");
        set("point.message_send", "-3");
        set("point.expire_days", "365");
        set("attendance.enabled", "false");
        var visitor = browser();
        assertThat(page(visitor, "/legal/terms")).contains("href=\"/legal/points\"", ">포인트 정책<");

        var html = page(visitor, "/legal/points");
        assertThat(html).contains("<title>포인트 정책 | Javaboard</title>", "<h1",
                "하루 한 번 로그인하면 10점을 받습니다.",
                "쪽지를 보낼 때 받는 사람마다 3점을 씁니다.",
                "받은 포인트는 365일이 지나면 사라집니다.",
                "포인트 내역은 2년 동안 보관합니다. 받은 달에서 2년이 지난 다음 달 15일에 그때 남은 포인트도 함께 사라집니다.",
                "정책 자유", "글쓰기 +10점, 글 읽기 -2점, 댓글 쓰기 +1점, 글 삭제 -10점, 추천 받기 +3점",
                "추천 받기 포인트는 다른 회원이 내 글을 추천할 때마다 받고",
                "쓴 지 90일이 지난 글에 댓글을 달면 댓글 포인트를 받지 않습니다.",
                "포인트가 모자라면 글·댓글을 쓰거나 글을 읽을 수 없습니다.");
        assertThat(html).as("a board the viewer may not see stays hidden").doesNotContain("운영진 비밀 게시판");
        assertThat(html).as("attendance off").doesNotContain("출석체크 하기");

        set("point.expire_days", "5년");
        set("point.comment_article_days", "18개월");
        assertThat(page(visitor, "/legal/points")).contains("받은 포인트는 5년이 지나면", "쓴 지 18개월이 지난 글에");

        set("point.comment_article_days", "0");
        assertThat(page(visitor, "/legal/points")).as("no limit").doesNotContain("지난 글에 댓글을 달면");

        set("attendance.enabled", "true");
        set("attendance.mode", "greeting");
        assertThat(page(visitor, "/legal/points")).contains("point-policy-attendance", "덕담(5~20자)을 쓰고 출석하면", "출석할 때 5~20자 중에서 뽑힌 수와 같으면");

        // Mini games: each while it is on.
        set("minigame.snail.enabled", "false");
        set("minigame.sutda.enabled", "false");
        set("minigame.comment_bot.enabled", "false");
        assertThat(page(visitor, "/legal/points")).doesNotContain("달팽이 경주", "댓글 봇");
        set("minigame.snail.enabled", "true");
        set("minigame.sutda.enabled", "true");
        set("minigame.comment_bot.enabled", "true");
        assertThat(page(visitor, "/legal/points")).contains("point-policy-minigame-snail", "1등이면 입력한 포인트의",
                "달팽이 경주 하기", "point-policy-minigame-sutda", "이기면 건 포인트를 모두 더한 것의 1.8배를 받고", "point-policy-minigame-comment-bot", "자기 글을 지우면 봇이 준 포인트를 회수하고, 그날은 봇이 더 오지 않습니다.");
    }

    @Test
    void theAppReadsTheSamePolicyAsJson() throws Exception {
        set("point.enabled", "true");
        set("point.login", "10");
        set("attendance.enabled", "false");
        var policy = send(request("/api/v1/points/policy"));
        assertThat(policy.statusCode()).as(policy.body()).isEqualTo(200);
        assertThat((String) com.jayway.jsonpath.JsonPath.read(policy.body(), "$.title")).isEqualTo("포인트 정책");
        java.util.List<String> lines = com.jayway.jsonpath.JsonPath.read(policy.body(), "$.sections[*].lines[*]");
        assertThat(lines).contains("하루 한 번 로그인하면 10점을 받습니다.");
        java.util.List<String> boards = com.jayway.jsonpath.JsonPath.read(policy.body(), "$.sections[*].rows[*].name");
        assertThat(boards).contains("정책 자유").doesNotContain("운영진 비밀 게시판");

        set("point.enabled", "false");
        assertThat(send(request("/api/v1/points/policy")).statusCode()).isEqualTo(404);
    }
}
