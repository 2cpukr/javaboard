package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: the notice screen of a board (게시판 관리 → 공지) lists and searches its posts; an administrator who may only
 * look at the boards menu (READ) finds posts by their title there, none by its text, and sees no 1:1 inquiry of a member.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminNoticeSearchSecurityTest extends BoardWebTest {

    private static final String READER = "ntcsec-reader";
    private static final String MANAGER = "ntcsec-manager";

    @Autowired private AdminUserRepository admins;

    private Board shared;
    private Board inquiry;
    private long open;
    private long secret;
    private long question;

    @BeforeAll
    void seed() throws Exception {
        allow(admin(READER), AclPermission.READ);
        var manager = admin(MANAGER);
        allow(manager, AclPermission.READ);
        allow(manager, AclPermission.MANAGE);
        members(Map.of("ntcsec-writer", "비밀공지쓴이"));
        var group = openGroup("ntcsec_group", "공지 보안 그룹");
        shared = board(group, "ntcsec_free", "자유", true);
        inquiry = board(group, "ntcsec_inquiry", "1:1 문의", true);
        grantDefaults("BOARD", shared.getId());
        grantDefaults("BOARD", inquiry.getId());
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                inquiry.getId());
        var writer = member("ntcsec-writer");
        open = write(writer, shared, "공개 글", "연락처 010-5555-6666");
        secret = write(writer, shared, "비밀 글", "연락처 010-3333-4444");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        question = write(writer, inquiry, "환불 문의", "연락처 010-3333-4444");
    }

    @Test
    void closedPostsAreFoundOnlyByThoseWhoManageTheBoards() throws Exception {
        assertThat(finds(MANAGER, shared, "?field=ALL&q=3333-4444", secret)).isTrue();
        assertThat(finds(MANAGER, inquiry, "", question)).isTrue();

        assertThat(finds(MANAGER, shared, "?field=ALL&q=5555-6666", open)).isTrue();
        assertThat(finds(READER, shared, "?field=ALL&q=5555-6666", open)).as("they may not read the board").isFalse();
        assertThat(finds(READER, shared, "?field=ALL&q=" + URLEncoder.encode("공개 글", StandardCharsets.UTF_8), open)).isTrue();

        assertThat(finds(READER, shared, "?field=ALL&q=3333-4444", secret)).isFalse();
        assertThat(finds(READER, inquiry, "?field=ALL&q=3333-4444", question)).isFalse();
        assertThat(finds(READER, inquiry, "", question)).isFalse();
        assertThat(finds(READER, shared, "", secret)).as("its title is shown to every reader of the board").isTrue();
    }

    private boolean finds(String username, Board board, String query, long id) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        return page(client, "/admin/boards/" + board.getId() + "/notices" + query)
                .contains("/boards/" + board.getCode() + "/" + id + "\"");
    }

    private AdminUser admin(String username) {
        return admins.save(new AdminUser(userRepository.save(new User(username, passwordEncoder.encode(PASSWORD))),
                AdminRole.ADMIN));
    }

    private void allow(AdminUser admin, AclPermission permission) {
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "boards", permission, AclSubjectType.ADMIN,
                String.valueOf(admin.getId())));
    }
}
