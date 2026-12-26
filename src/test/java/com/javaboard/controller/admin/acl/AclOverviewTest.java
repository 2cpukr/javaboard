package com.javaboard.controller.admin.acl;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.acl.AclOverviewService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The permission overview (권한 관리, {@code /admin/acl}): groups then their boards, who may do what (a board without
 * rules shows its group's, dimmed), and for a chosen level, member group or member whether it may and which rule
 * decides; only the kinds whose admin menu the administrator may read. Usernames start with "aov-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AclOverviewTest extends BoardWebTest {

    private static final String ADMIN = "aov-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserGroupRepository userGroupRepository;

    @Autowired
    private UserGroupMemberRepository membershipRepository;

    private BoardGroup group;
    private Board open;
    private Board vip;

    @BeforeAll
    void seed() {
        var hash = passwordEncoder.encode(PASSWORD);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User(ADMIN, hash)), AdminRole.ADMIN)));
        var onlyAcl = adminUserRepository.save(new AdminUser(userRepository.save(new User("aov-only-acl", hash)), AdminRole.ADMIN));
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, AclOverviewService.MENU, AclPermission.READ,
                AclSubjectType.ADMIN, String.valueOf(onlyAcl.getId())));
        adminUserRepository.save(new AdminUser(userRepository.save(new User("aov-no-menu", hash)), AdminRole.ADMIN));

        var vips = userGroupRepository.save(new UserGroup("AOV_VIP", "권한VIP", null));
        var vipMember = userRepository.save(new User("aov-vip", hash));
        membershipRepository.save(new UserGroupMember(vipMember, vips));
        var blocked = userRepository.save(new User("aov-blocked", hash));
        members().nickname("aov-vip", "aov-vip-nick");
        members().nickname("aov-blocked", "aov-blocked-nick");

        group = openGroup("aov_group", "권한 그룹");
        open = board(group, "aov_open", "그룹 따르는 게시판", true);
        vip = board(group, "aov_vip", "VIP 게시판", true);
        allow("BOARD", vip.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        allow("BOARD", vip.getId(), AclPermission.READ, AclSubjectType.GROUP, "AOV_VIP");
        allow("BOARD", vip.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "3");
        aclPolicyRepository.save(new AclPolicy("BOARD", String.valueOf(vip.getId()), AclPermission.LIST, AclSubjectType.USER,
                String.valueOf(blocked.getId()), AclEffect.DENY, AclPolicy.DEFAULT_PRIORITY));
    }

    private String overview(String query) throws Exception {
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        return page(admin, "/admin/acl" + query);
    }

    /** The table row of a resource. */
    private static String row(String page, String type, Object key) {
        var start = page.indexOf("data-type=\"" + type + "\" data-key=\"" + key + "\"");
        assertThat(start).as(type + " " + key).isPositive();
        return page.substring(start, page.indexOf("</tr>", start));
    }

    @Test
    void everyResourceShowsWhoMayDoWhat() throws Exception {
        var page = overview("");
        assertThat(page).contains("권한 관리", "acl-ui/acl-overview-", "id=\"acl-dialog\"")
                .satisfies(inOrder("data-key=\"" + group.getId() + "\"", "data-key=\"" + open.getId() + "\"",
                        "data-key=\"" + vip.getId() + "\""));
        assertThat(row(page, "BOARD_GROUP", group.getId())).contains(">누구나<", ">회원만<").doesNotContain("따로 정함");
        assertThat(row(page, "BOARD", open.getId())).contains("권한 그룹 그룹과 같음", "text-slate-400", ">회원만<",
                "data-parent-type=\"BOARD_GROUP\"", "data-parent-key=\"" + group.getId() + "\"");
        assertThat(row(page, "BOARD", vip.getId())).contains("따로 정함", "권한VIP", ">레벨 3부터<", "예외 1")
                .doesNotContain("그룹과 같음");
    }

    @Test
    void whoLooksAfterABoardIsNamedOnceAndNotInEveryColumn() throws Exception {
        var kept = board(group, "aov_kept", "맡긴 게시판", true);
        var keeper = String.valueOf(userRepository.findByUsername("aov-vip").orElseThrow().getId());
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE, AclPermission.MANAGE}) {
            allow("BOARD", kept.getId(), permission, AclSubjectType.USER, keeper);
        }
        allow("BOARD", kept.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        var row = row(overview(""), "BOARD", kept.getId());
        assertThat(row).satisfies(inOrder("맡은 사람만", ">회원만<", "맡은 사람만", "aov-vip-nick"));
        assertThat(row.split("aov-vip-nick", -1)).as("under 맡은 사람 only").hasSize(2);
    }

    @Test
    void aChosenSubjectShowsWhetherItMayAndWhy() throws Exception {
        var level = row(overview("?subject=LEVEL:2"), "BOARD", vip.getId());
        assertThat(level).satisfies(inOrder("acl-allow", "누구나", "acl-deny", "규칙 없음", "acl-deny", "규칙 없음"));

        var group = row(overview("?subject=GROUP:AOV_VIP"), "BOARD", vip.getId());
        assertThat(group).satisfies(inOrder("acl-allow", "acl-allow", "권한VIP"));
        assertThat(row(overview("?subject=GROUP:AOV_VIP"), "BOARD", open.getId())).as("the group's rules")
                .satisfies(inOrder("acl-allow", "acl-allow", "acl-allow"));

        var member = overview("?member=aov-vip-nick");
        assertThat(member).contains(">aov-vip-nick<");
        assertThat(row(member, "BOARD", vip.getId())).satisfies(inOrder("acl-allow", "acl-allow", "권한VIP"));
        assertThat(row(overview("?member=aov-blocked-nick"), "BOARD", vip.getId())).contains("acl-deny", "거부: aov-blocked");

        assertThat(overview("?member=" + URLEncoder.encode("없는회원", StandardCharsets.UTF_8))).contains("회원을 찾을 수 없습니다.");
        assertThat(overview("?member=aov-vip")).as("no usernames").contains("회원을 찾을 수 없습니다.");
        assertThat(overview("?subject=LEVEL:999")).contains("없는 레벨입니다.");
    }

    @Test
    void onlyKindsOfMenusTheAdministratorMayReadAreListed() throws Exception {
        HttpClient onlyAcl = browser();
        login(onlyAcl, "aov-only-acl", PASSWORD);
        assertThat(page(onlyAcl, "/admin/acl")).contains("권한을 볼 수 있는 대상이 없습니다.")
                .doesNotContain("data-key=\"" + vip.getId() + "\"");
        var noMenu = browser();
        login(noMenu, "aov-no-menu", PASSWORD);
        assertThat(get(noMenu, "/admin/acl").statusCode()).isEqualTo(403);
    }
}
