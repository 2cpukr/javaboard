package com.javaboard.controller.admin.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A member's posts and comments on the whole site for administrators: from 회원 관리 and from 신고 관리 (an
 * administrator with only the reports menu reaches it there). Usernames start with "activity-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuthorActivityAdminTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Long writerId;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("activity-writer", "활동작가", "activity-other", "활동다른이"));
        var hash = passwordEncoder.encode(PASSWORD);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User("activity-super", hash)), AdminRole.SUPER_ADMIN)));
        var reportsOnly = adminUserRepository.save(new AdminUser(userRepository.save(new User("activity-reports", hash)), AdminRole.ADMIN));
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "reports", AclPermission.READ,
                AclSubjectType.ADMIN, String.valueOf(reportsOnly.getId())));
        var group = openGroup("activity_group", "활동 그룹");
        Board first = board(group, "activity_one", "활동 하나", true);
        Board second = board(group, "activity_two", "활동 둘", true);
        var writer = member("activity-writer");
        write(writer, first, "첫 게시판 글", "내용");
        long article = write(writer, second, "둘째 게시판 글", "내용");
        write(member("activity-other"), first, "다른 회원 글", "내용");
        var path = "/boards/" + second.getCode() + "/" + article;
        submitForm(writer, path, path + "/comments", Map.of("content", "내가 단 댓글"));
        writerId = Long.valueOf(userId("activity-writer"));
    }

    @Test
    void theMemberListOpensEveryPostAndCommentOfTheMember() throws Exception {
        var posts = html("/admin/members/" + writerId + "/activity", "activity-super");
        assertThat(posts.statusCode()).isEqualTo(200);
        assertThat(posts.body()).contains("활동작가", "첫 게시판 글", "둘째 게시판 글", "2건", "활동 하나", "활동 둘")
                .doesNotContain("다른 회원 글");

        var oneBoard = html("/admin/members/" + writerId + "/activity?board="
                + jdbcTemplate.queryForObject("SELECT id FROM boards WHERE code = 'activity_one'", Long.class), "activity-super");
        assertThat(oneBoard.body()).contains("첫 게시판 글").doesNotContain("둘째 게시판 글");

        var comments = html("/admin/members/" + writerId + "/activity?type=comments", "activity-super");
        assertThat(comments.body()).contains("내가 단 댓글", "둘째 게시판 글", "1건");

        assertThat(html("/admin/members", "activity-super").body())
                .contains("href=\"/admin/members/" + writerId + "/activity\"");
        assertThat(html("/admin/members/999999/activity", "activity-super").statusCode()).isEqualTo(404);
    }

    @Test
    void anAdministratorWithOnlyTheReportsMenuSeesItFromReports() throws Exception {
        var page = html("/admin/reports/authors/" + writerId, "activity-reports");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("첫 게시판 글", "href=\"/admin/reports\"");
        assertThat(html("/admin/members/" + writerId + "/activity", "activity-reports").statusCode()).isEqualTo(403);
    }

    private java.net.http.HttpResponse<String> html(String path, String username) throws Exception {
        return send(request(path, username, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE));
    }
}
