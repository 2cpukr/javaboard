package com.javaboard.controller.wordfilter;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: the word search of the banned-word menu does not read secret posts and 1:1 inquiries (often with a phone
 * number or an account) to an administrator who was given that menu only. Usernames start with "scansec-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WordScanSecretSecurityTest extends BoardWebTest {

    private static final String WORDS_ADMIN = "scansec-admin";
    private static final String SUPER_ADMIN = "scansec-super";
    private static final String PASSWORD = "ScanSec!pass1";
    private static final String API = "/api/admin/word-filter/scan";

    @Autowired private AdminUserRepository admins;

    private AdminUser wordsAdmin;
    private Board inquiry;
    private String openPost;
    private String secretPost;
    private String question;

    @BeforeAll
    void seed() throws Exception {
        wordsAdmin = admin(WORDS_ADMIN, AdminRole.ADMIN);
        for (var permission : List.of(AclPermission.READ, AclPermission.MANAGE)) {
            aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "word-filter", permission,
                    AclSubjectType.ADMIN, String.valueOf(wordsAdmin.getId())));
        }
        admin(SUPER_ADMIN, AdminRole.SUPER_ADMIN);
        members(Map.of("scansec-writer", "단어찾기비밀쓴이"));
        var group = openGroup("scansec_group", "비밀 찾기 그룹");
        var shared = board(group, "scansec_free", "자유", true);
        inquiry = board(group, "scansec_inquiry", "1:1 문의", true);
        grantDefaults("BOARD", shared.getId());
        grantDefaults("BOARD", inquiry.getId());
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                inquiry.getId());
        var writer = member("scansec-writer");
        openPost = "/boards/scansec_free/" + write(writer, shared, "공개 글", "연락처 zq010-5555");
        long secret = write(writer, shared, "비밀 글", "연락처 zq010-5555");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        secretPost = "/boards/scansec_free/" + secret;
        question = "/boards/scansec_inquiry/" + write(writer, inquiry, "환불 문의", "연락처 zq010-5555");
        for (var path : List.of(openPost, secretPost)) {
            submitForm(writer, path, path + "/comments", Map.of("content", "제 번호 zq010-5555"));
        }
        jdbcTemplate.update("UPDATE article_comments SET is_secret = TRUE WHERE article_id = ?",
                Long.valueOf(openPost.substring(openPost.lastIndexOf('/') + 1)));
    }

    @Test
    void closedPostsAreFoundOnlyForThoseWhoMayReadThem() throws Exception {
        assertThat(scan(SUPER_ADMIN)).anyMatch(link -> link.equals(openPost)).anyMatch(link -> link.equals(secretPost))
                .anyMatch(link -> link.equals(question)).anyMatch(link -> link.startsWith(openPost + "#comment-"));
        // The search is kept for everyone with the menu: what is shown of it depends on who looks.
        assertThat(links(WORDS_ADMIN)).containsExactly(openPost);

        assertThat(scan(WORDS_ADMIN)).containsExactly(openPost);

        // Someone who manages the board reads its secret posts there too.
        aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(inquiry.getId()), AclPermission.MANAGE,
                AclSubjectType.USER, String.valueOf(wordsAdmin.getUser().getId())));
        assertThat(scan(WORDS_ADMIN)).containsExactlyInAnyOrder(openPost, question);
    }

    private AdminUser admin(String username, AdminRole role) {
        return admins.save(new AdminUser(userRepository.save(new User(username, passwordEncoder.encode(PASSWORD))), role));
    }

    private List<String> scan(String username) throws Exception {
        var started = sendJson("POST", API, username, PASSWORD,
                "{\"words\":\"zq010\",\"kinds\":[\"article-content\",\"comment\"]}");
        assertThat(started.statusCode()).as(started.body()).isEqualTo(202);
        for (var tries = 0; tries < 100; tries++) {
            if (!JsonPath.parse(status(username)).read("$.running", Boolean.class)) {
                return links(username);
            }
            Thread.sleep(100);
        }
        throw new AssertionError("The word scan did not finish");
    }

    private List<String> links(String username) throws Exception {
        return JsonPath.read(status(username), "$.hits[*].link");
    }

    private String status(String username) throws Exception {
        var status = send(request(API, username, PASSWORD).GET());
        assertThat(status.statusCode()).as(status.body()).isEqualTo(200);
        return status.body();
    }
}
