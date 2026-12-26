package com.javaboard.controller.admin.message;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Members give an optional reason when they block; administrators see members by how many blocked them and the reasons,
 * not who blocked them. Usernames start with "mba-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberBlockAdminTest extends BoardWebTest {

    private static final String ADMIN = "mba-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    @BeforeAll
    void seed() {
        members(Map.of("mba-loud", "시끄러운이", "mba-quiet", "조용한이", "mba-one", "차단인하나", "mba-two", "차단인둘"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @Test
    void blocksCarryAnOptionalReasonAndAdministratorsSeeTheMostBlockedFirst() throws Exception {
        var one = member("mba-one");
        assertThat(page(one, "/my/blocks")).contains("name=\"reason\"", "차단 사유");
        submitForm(one, "/my/blocks", "/my/blocks", Map.of("nickname", "시끄러운이", "reason", "  욕설 쪽지를 계속 보냄 "));
        submitForm(one, "/my/blocks", "/my/blocks", Map.of("nickname", "조용한이"));
        submitForm(member("mba-two"), "/my/blocks", "/my/blocks", Map.of("nickname", "시끄러운이"));
        assertThat(submitForm(one, "/my/blocks", "/my/blocks", Map.of("nickname", "차단인둘", "reason", "가".repeat(201)))
                .body()).contains("차단 사유는 200자까지");

        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(page(admin, "/admin/member-blocks")).satisfies(inOrder("시끄러운이", ">2<", "조용한이", ">1<"))
                .doesNotContain("차단인하나", "차단인둘");
        // Members an administrator blocked are in another menu.
        assertThat(page(admin, "/admin/member-blocks")).contains("회원끼리 차단", "href=\"/admin/members?status=BLOCKED\"");
        var loud = userId("mba-loud");
        assertThat(page(admin, "/admin/member-blocks/" + loud)).contains("시끄러운이", "욕설 쪽지를 계속 보냄", "(사유 없음)")
                .doesNotContain("차단인하나", "차단인둘");
    }
}
