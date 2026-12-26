package com.javaboard.controller.admin.menu;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.repository.board.BoardGroupRepository;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An administrator who may only look at a menu (READ without MANAGE) gets its page marked read-only, so the buttons
 * that change things (data-manage) are hidden and its forms locked; one who may change it does not. Usernames start
 * with "ro-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminReadOnlyMenuTest extends WebIntegrationTest {

    private static final String PASSWORD = "ReadOnly!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BoardGroupRepository boardGroups;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeAll
    void seed() {
        var viewer = admin("ro-viewer");
        allow(viewer, "member-groups", AclPermission.READ);
        allow(viewer, "acl", AclPermission.READ);
        allow(viewer, "board-groups", AclPermission.READ);
        boardGroups.save(new BoardGroup("ro_group", "읽기 그룹", 0, true));
        var manager = admin("ro-manager");
        allow(manager, "member-groups", AclPermission.READ);
        allow(manager, "member-groups", AclPermission.MANAGE);
    }

    private AdminUser admin(String username) {
        return adminUserRepository.save(new AdminUser(userRepository.save(new User(username,
                passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
    }

    private void allow(AdminUser admin, String menu, AclPermission permission) {
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, menu, permission, AclSubjectType.ADMIN,
                String.valueOf(admin.getId())));
    }

    private String page(String username, String path) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        var response = get(client, path);
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    @Test
    void aMenuOnlyLookedAtHidesItsChangeButtons() throws Exception {
        var html = page("ro-viewer", "/admin/member-groups");
        assertThat(html).containsPattern("<body class=\"[^\"]*\\badmin-read-only\\b")
                .contains("/admin/common-ui/read-only", "<button data-manage type=\"button\" id=\"open-create\"");
    }

    @Test
    void aMenuThatMayBeChangedShowsThem() throws Exception {
        var html = page("ro-manager", "/admin/member-groups");
        assertThat(html).doesNotContain("admin-read-only", "/admin/common-ui/read-only");
    }

    @Test
    void thePermissionOverviewSaysPerRowWhetherItsPermissionsMayBeChanged() throws Exception {
        var html = page("ro-viewer", "/admin/acl");
        assertThat(html).contains("data-read-only=\"true\"").doesNotContain("data-read-only=\"false\"");
    }
}
