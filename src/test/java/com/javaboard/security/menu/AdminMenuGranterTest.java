package com.javaboard.security.menu;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpClient;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An administrator trusted to give menu permissions: up to their own levels, never to themselves, a super
 * administrator or another one trusted so, and without passing the trust on or arranging the menus.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminMenuGranterTest extends WebIntegrationTest {

    private static final String PASSWORD = "Grant!pass1";
    private static final String OWN = "\"members\":\"MANAGE\",\"boards\":\"READ\"";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private AdminUser superAdmin;
    private AdminUser deputy;
    private AdminUser otherDeputy;
    private AdminUser worker;

    @BeforeAll
    void seedAccounts() {
        superAdmin = admin("granter-super", AdminRole.SUPER_ADMIN);
        deputy = admin("granter-deputy", AdminRole.ADMIN);
        otherDeputy = admin("granter-other", AdminRole.ADMIN);
        worker = admin("granter-worker", AdminRole.ADMIN);
    }

    @BeforeEach
    void setLevels() throws Exception {
        assertThat(save("granter-super", deputy, "{\"menus\":{" + OWN + "},\"menuGranter\":true}")).isEqualTo(200);
        assertThat(save("granter-super", otherDeputy, "{\"menus\":{},\"menuGranter\":true}")).isEqualTo(200);
        assertThat(save("granter-super", worker, "{\"menus\":{\"settings\":\"MANAGE\",\"boards\":\"MANAGE\"},\"menuGranter\":false}")).isEqualTo(200);
    }

    private AdminUser admin(String username, AdminRole role) {
        return adminUserRepository.save(new AdminUser(userRepository.save(new User(username, passwordEncoder.encode(PASSWORD))), role));
    }

    private static String path(AdminUser admin) {
        return "/api/admin/users/" + admin.getId() + "/menu-permissions";
    }

    private int save(String as, AdminUser target, String json) throws Exception {
        return sendJson("PUT", path(target), as, PASSWORD, json).statusCode();
    }

    private String levelOf(AdminUser admin, String menu) throws Exception {
        var view = send(request(path(admin), "granter-super", PASSWORD)).body();
        return JsonPath.<List<String>>read(view, "$.menus[?(@.key=='" + menu + "')].level").getFirst();
    }

    private HttpClient signedIn(String username) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        return client;
    }

    @Test
    void aDeputyGivesWhatTheyHaveAndTheRestStays() throws Exception {
        assertThat(save("granter-deputy", worker, "{\"menus\":{\"members\":\"MANAGE\"}}")).isEqualTo(200);
        assertThat(levelOf(worker, "members")).isEqualTo("MANAGE");
        assertThat(levelOf(worker, "settings")).as("a menu the deputy does not have").isEqualTo("MANAGE");
        assertThat(levelOf(worker, "boards")).as("a level above the deputy's").isEqualTo("MANAGE");
        var audit = lastAudit("ADMIN_PERMISSION_UPDATE");
        assertThat(((Number) audit.get("admin_user_id")).longValue()).isEqualTo(deputy.getId());
        assertThat(audit.get("target_id")).isEqualTo(String.valueOf(worker.getId()));
        assertThat(audit.get("detail")).isEqualTo("username=granter-deputy, menus=boards:MANAGE,members:MANAGE,settings:MANAGE");

        assertThat(save("granter-deputy", worker, "{\"menus\":{}}")).isEqualTo(200);
        assertThat(levelOf(worker, "members")).as("taken back").isEqualTo("NONE");
        assertThat(levelOf(worker, "settings")).isEqualTo("MANAGE");
    }

    @Test
    void nothingAboveTheirOwnLevelIsGivenOrTaken() throws Exception {
        for (var refused : List.of("\"settings\":\"READ\"", "\"settings\":\"NONE\"", "\"boards\":\"MANAGE\"", "\"boards\":\"READ\"",
                "\"reports\":\"READ\"", "\"members\":\"MANAGE\",\"policies\":\"MANAGE\"")) {
            assertThat(save("granter-deputy", worker, "{\"menus\":{" + refused + "}}")).as(refused).isEqualTo(403);
        }
        for (var superOnly : List.of("mail", "menus")) {
            assertThat(save("granter-deputy", worker, "{\"menus\":{\"" + superOnly + "\":\"READ\"}}")).as(superOnly).isEqualTo(400);
        }
        assertThat(levelOf(worker, "settings")).isEqualTo("MANAGE");
        assertThat(levelOf(worker, "members")).as("nothing of a refused save is kept").isEqualTo("NONE");
    }

    @Test
    void themselvesSuperAdministratorsAndOtherDeputiesAreOutOfReach() throws Exception {
        for (var target : List.of(deputy, otherDeputy)) {
            assertThat(save("granter-deputy", target, "{\"menus\":{" + OWN + "}}")).isEqualTo(403);
            assertThat(send(request(path(target), "granter-deputy", PASSWORD)).statusCode()).isEqualTo(403);
        }
        assertThat(save("granter-deputy", superAdmin, "{\"menus\":{}}")).isEqualTo(400);
        for (var trust : List.of("true", "false")) {
            assertThat(save("granter-deputy", worker, "{\"menus\":{},\"menuGranter\":" + trust + "}")).isEqualTo(403);
        }
        assertThat(adminUserRepository.findById(worker.getId()).orElseThrow().isMenuGranter()).isFalse();
        assertThat(send(request(path(worker), "granter-deputy", PASSWORD)).body())
                .as("sign-in names are for super administrators").doesNotContain("granter-worker");
    }

    @Test
    void theScreenShowsADeputyOnlyWhatTheyMayGiveAndNoArranging() throws Exception {
        var client = signedIn("granter-deputy");
        var screen = get(client, "/admin/menus");
        assertThat(screen.statusCode()).isEqualTo(200);
        assertThat(screen.body()).contains("내가 가진 권한까지만", "admin-read-only", "class=\"menus-link", "value=\"" + worker.getId() + "\"",
                        "name=\"level-members\" value=\"MANAGE\"", "name=\"level-boards\" value=\"READ\"")
                .doesNotContain("name=\"level-boards\" value=\"MANAGE\"", "name=\"level-settings\"", "data-key=\"mail\"", "id=\"menu-granter\"",
                        "<option value=\"" + deputy.getId() + "\"", "<option value=\"" + otherDeputy.getId() + "\"", "granter-worker");
        for (var change : List.of("/api/admin/menus/reset", "/api/admin/menus/groups")) {
            assertThat(sendJson("POST", change, "granter-deputy", PASSWORD, "{\"name\":\"x\"}").statusCode()).isEqualTo(403);
        }
        assertThat(get(signedIn("granter-worker"), "/admin/menus").statusCode()).isEqualTo(403);
        assertThat(get(signedIn("granter-worker"), "/admin/dashboard").body()).doesNotContain("menus-link");
    }

    @Test
    void theTrustEndsAtOnceAndWithTheRole() throws Exception {
        var client = signedIn("granter-deputy");
        assertThat(save("granter-super", deputy, "{\"menus\":{" + OWN + "}}")).as("left out: as it is").isEqualTo(200);
        assertThat(get(client, "/admin/menus").statusCode()).isEqualTo(200);
        assertThat(save("granter-super", deputy, "{\"menus\":{" + OWN + "},\"menuGranter\":false}")).isEqualTo(200);
        assertThat(lastAudit("ADMIN_PERMISSION_UPDATE").get("detail"))
                .isEqualTo("username=granter-super, menu_granter=false, menus=boards:READ,members:MANAGE");
        assertThat(get(client, "/admin/menus").statusCode()).isEqualTo(403);
        assertThat(save("granter-deputy", worker, "{\"menus\":{}}")).isEqualTo(403);

        var leaving = admin("granter-leaving", AdminRole.ADMIN);
        assertThat(save("granter-super", leaving, "{\"menus\":{},\"menuGranter\":true}")).isEqualTo(200);
        assertThat(sendJson("PUT", "/api/admin/users/" + leaving.getId() + "/standing", "granter-super", PASSWORD,
                "{\"role\":\"SUPER_ADMIN\",\"active\":true}").statusCode()).isLessThan(300);
        assertThat(adminUserRepository.findById(leaving.getId()).orElseThrow().isMenuGranter()).isFalse();
    }
}
