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
 * rules says it is as its group), and for a chosen level, member group or member whether it may and, if not, who may; only the kinds whose admin menu the administrator may read. Usernames start with "aov-".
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
        assertThat(row(page, "BOARD_GROUP", group.getId())).contains(">누구나<", ">회원만<").contains("data-own=\"false\"").doesNotContain("acl-differs");
        assertThat(row(page, "BOARD", open.getId())).contains(">그룹과 같음<",
                "data-parent-key=\"" + group.getId() + "\"").contains("data-own=\"false\"").doesNotContain(">회원만<");
        assertThat(row(page, "BOARD", vip.getId())).contains("data-own=\"true\"", "권한VIP", ">Lv 3부터<", "예외 1")
                .doesNotContain("그룹과 같음").satisfies(inOrder("acl-differs", "누구나, 예외 1", "acl-differs", "권한VIP", "acl-differs", "Lv 3부터", "acl-differs", "맡은 사람만"));
        assertThat(page).contains("id=\"acl-own-only\"");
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
        assertThat(level).satisfies(inOrder("acl-allow", "acl-deny", "권한VIP", "acl-deny", "Lv 3부터"));

        var group = row(overview("?subject=GROUP:AOV_VIP"), "BOARD", vip.getId());
        assertThat(group).satisfies(inOrder("acl-allow", "acl-allow", "acl-deny", "Lv 3부터"));
        assertThat(row(overview("?subject=GROUP:AOV_VIP"), "BOARD", open.getId())).as("the group's rules")
                .satisfies(inOrder("acl-allow", "acl-allow", "acl-allow"));

        var member = overview("?member=aov-vip-nick");
        assertThat(member).contains(">aov-vip-nick<", "Lv 2, 권한VIP.").doesNotContain("acl-own-only");
        assertThat(row(member, "BOARD", vip.getId())).satisfies(inOrder("acl-allow", "acl-allow", "acl-deny", "Lv 3부터"));
        assertThat(row(overview("?member=aov-blocked-nick"), "BOARD", vip.getId())).contains("acl-deny", "거부: aov-blocked");

        assertThat(overview("?member=" + URLEncoder.encode("없는회원", StandardCharsets.UTF_8))).contains("회원을 찾을 수 없습니다.");
        assertThat(overview("?member=aov-vip")).as("no usernames").contains("회원을 찾을 수 없습니다.");
        assertThat(overview("?subject=LEVEL:999")).contains("없는 레벨입니다.");
    }

    @Test
    void aBoardWithItsOwnRulesSaysOnlyWhatIsDifferentFromItsGroup() throws Exception {
        var sellers = userGroupRepository.save(new UserGroup("AOV_SELLER", "권한판매자", null));
        var market = openGroup("aov_market", "권한 장터 그룹");
        var keeper = userRepository.save(new User("aov-keeper", passwordEncoder.encode(PASSWORD)));
        members().nickname("aov-keeper", "aov-keeper-nick");
        allow("BOARD_GROUP", market.getId(), AclPermission.MANAGE, AclSubjectType.USER, String.valueOf(keeper.getId()));
        var board = board(market, "aov_trade", "권한 장터", true);
        for (var rule : aclPolicyRepository.findByResourceTypeAndResourceKey("BOARD_GROUP", String.valueOf(market.getId()))) {
            allow("BOARD", board.getId(), rule.getAction(), rule.getSubjectType(), rule.getSubjectKey());
        }
        allow("BOARD", board.getId(), AclPermission.WRITE, AclSubjectType.GROUP, sellers.getCode());
        var closed = board(market, "aov_closed", "권한 닫은 게시판", false);
        allow("BOARD", closed.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");

        var page = overview("");
        assertThat(row(page, "BOARD", board.getId())).as("a member group changes nothing where every member may")
                .contains("data-own=\"true\"", "따로 정했지만 지금은 그룹과 같음").doesNotContain("권한판매자", "닫힘");
        assertThat(row(page, "BOARD", closed.getId())).contains("닫힘", "aov-keeper-nick 빠짐");
    }

    @Test
    void aTopAdministratorMayDoEverythingWhateverTheRules() throws Exception {
        adminUserRepository.save(new AdminUser(userRepository.save(new User("aov-top", passwordEncoder.encode(PASSWORD))),
                AdminRole.SUPER_ADMIN));
        members().nickname("aov-top", "aov-top-nick");
        var page = overview("?member=aov-top-nick");
        assertThat(page).contains("최고 관리자.", "모든 게시판에서 다 할 수 있습니다.");
        assertThat(row(page, "BOARD", vip.getId())).contains("acl-allow", ">맡음<").doesNotContain("acl-deny");
    }

    @Test
    void savingWhatTheGroupHasFollowsTheGroupAgain() throws Exception {
        var board = board(group, "aov_back", "되돌린 게시판", true);
        var path = "/api/admin/acl/BOARD/" + board.getId();
        var parents = aclPolicyRepository.findByResourceTypeAndResourceKey("BOARD_GROUP", String.valueOf(group.getId())).stream()
                .map(rule -> grant(rule.getSubjectType(), rule.getSubjectKey(), rule.getAction())).toList();
        var more = String.join(",", parents) + "," + grant(AclSubjectType.GROUP, "AOV_VIP", AclPermission.WRITE);

        assertThat(sendJson("PUT", path, ADMIN, PASSWORD, "{\"grants\":[" + more + "]}").body())
                .as("a rule that changes nothing today is kept").contains("\"inherited\":false");
        assertThat(aclPolicyRepository.findByResourceTypeAndResourceKey("BOARD", String.valueOf(board.getId())))
                .anyMatch(rule -> rule.getSubjectKey().equals("AOV_VIP"));
        assertThat(send(request("/api/admin/acl/BOARD_GROUP/" + group.getId(), ADMIN, PASSWORD)).body())
                .satisfies(inOrder("\"following\":[", "그룹 따르는 게시판", "\"separate\":[", "되돌린 게시판"));

        assertThat(sendJson("PUT", path, ADMIN, PASSWORD, "{\"grants\":[" + String.join(",", parents) + "]}").body())
                .contains("\"inherited\":true");
        assertThat(aclPolicyRepository.findByResourceTypeAndResourceKey("BOARD", String.valueOf(board.getId()))).isEmpty();
    }

    private static String grant(AclSubjectType type, String key, AclPermission permission) {
        return "{\"subjectType\":\"%s\",\"subjectKey\":\"%s\",\"permission\":\"%s\"}".formatted(type, key, permission);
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
