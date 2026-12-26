package com.javaboard.service.acl;

import com.javaboard.security.acl.AclSubject;
import com.javaboard.domain.member.MemberStatus;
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
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.DatabaseUserDetailsService;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.acl.subject.AclSubjectSources;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The member ACL on two made-up resource types shaped like boards: {@code TEST_GROUP} keys start with "g", and a
 * {@code TEST_BOARD} key "g1.b1" belongs to the group "g1" and follows its rules while it has none of its own.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Import(MemberAclTest.Resources.class)
// The same settings as AclQueryCountTest, so the two share one context.
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class MemberAclTest extends WebIntegrationTest {

    private static final String PASSWORD = "Acl!pass1";

    record TestResourceType(String type, String adminMenu, Predicate<String> existing,
                            Function<String, Optional<AclResourceRef>> parent)
            implements AclResourceType {
        @Override
        public boolean exists(String key) {
            return existing.test(key);
        }

        @Override
        public Optional<AclResourceRef> parentOf(String key) {
            return parent.apply(key);
        }
    }

    /** A service guarded the way board services will be. */
    static class BoardProbe {
        @PreAuthorize("hasPermission(#key, 'TEST_BOARD', 'READ')")
        public String read(String key) {
            return key;
        }

        @PreAuthorize("hasPermission(#key, null, 'READ')")
        public String noType(String key) {
            return key;
        }

        @PreAuthorize("hasPermission(#key, 'TEST_BOARF', 'READ')")
        public String typo(String key) {
            return key;
        }

        @PreAuthorize("hasPermission(#key, 'TEST_BOARD', 'FLY')")
        public String fly(String key) {
            return key;
        }
    }

    @TestConfiguration
    static class Resources {
        @Bean
        AclResourceType testGroupType() {
            return new TestResourceType("TEST_GROUP", "settings", key -> key.startsWith("g"), key -> Optional.empty());
        }

        @Bean
        AclResourceType testBoardType() {
            return new TestResourceType("TEST_BOARD", "settings", key -> key.contains(".b"),
                    key -> Optional.of(new AclResourceRef("TEST_GROUP", key.substring(0, key.indexOf('.')))));
        }

        @Bean
        BoardProbe boardProbe() {
            return new BoardProbe();
        }
    }

    @Autowired
    private MemberAclService acl;

    @Autowired
    private AclPolicyRepository rules;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserGroupRepository groupRepository;

    @Autowired
    private UserGroupMemberRepository membershipRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private DatabaseUserDetailsService userDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private BoardProbe probe;

    @Autowired
    private AdminMenuRegistry menus;

    @Autowired
    private AclSubjectSources subjectSources;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeAll
    void seed() {
        var hash = passwordEncoder.encode(PASSWORD);
        var writers = groupRepository.save(new UserGroup("ACL_WRITERS", "글쓴이", null));
        var retired = new UserGroup("ACL_RETIRED", "지난그룹", null);
        retired.setIsActive(false);
        retired = groupRepository.save(retired);
        var member = userRepository.save(new User("acl-member", hash));
        members().nickname("acl-member", "권한회원");
        membershipRepository.save(new UserGroupMember(member, writers));
        membershipRepository.save(new UserGroupMember(member, retired));
        userRepository.save(new User("acl-other", hash));
        var blocked = new User("acl-blocked", hash);
        blocked.setStatus(MemberStatus.BLOCKED);
        membershipRepository.save(new UserGroupMember(userRepository.save(blocked), writers));
        adminUserRepository.save(new AdminUser(userRepository.save(new User("acl-super", hash)), AdminRole.SUPER_ADMIN));
        adminUserRepository.save(new AdminUser(userRepository.save(new User("acl-admin", hash)), AdminRole.ADMIN));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        rules.deleteAll(rules.findAll().stream().filter(rule -> rule.getResourceType().startsWith("TEST_")
                || rule.getResourceType().equals(AdminMenuAccess.RESOURCE_TYPE)).toList());
    }

    private Authentication signedIn(String username) {
        var principal = userDetailsService.loadUserByUsername(username);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    private boolean can(String username, String type, String key, AclPermission permission) {
        return acl.hasPermission(username == null ? null : signedIn(username), type, key, permission);
    }

    private void rule(String type, String key, AclPermission permission, AclSubjectType subject, String subjectKey,
                      AclEffect effect, int priority) {
        rules.save(new AclPolicy(type, key, permission, subject, subjectKey, effect, priority));
    }

    private void allow(String type, String key, AclPermission permission, AclSubjectType subject, String subjectKey) {
        rules.save(AclPolicy.allow(type, key, permission, subject, subjectKey));
    }

    private long userId(String username) {
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    @Test
    void groupRulesCountOnlyForMembersOfActiveGroups() {
        allow("TEST_GROUP", "g1", AclPermission.READ, AclSubjectType.GROUP, "ACL_WRITERS");
        allow("TEST_GROUP", "g1", AclPermission.WRITE, AclSubjectType.GROUP, "ACL_RETIRED");

        assertThat(can("acl-member", "TEST_GROUP", "g1", AclPermission.READ)).isTrue();
        assertThat(can("acl-member", "TEST_GROUP", "g1", AclPermission.WRITE)).as("inactive group").isFalse();
        assertThat(can("acl-other", "TEST_GROUP", "g1", AclPermission.READ)).isFalse();
        assertThat(can(null, "TEST_GROUP", "g1", AclPermission.READ)).isFalse();
        assertThat(can("acl-blocked", "TEST_GROUP", "g1", AclPermission.READ)).as("blocked member").isFalse();
        assertThat(can("acl-member", "TEST_GROUP", "g1", AclPermission.DELETE)).as("no rule means no").isFalse();
    }

    @Test
    void everyoneMembersAndDenyRules() {
        allow("TEST_GROUP", "g2", AclPermission.READ, AclSubjectType.LEVEL, "1");
        allow("TEST_GROUP", "g2", AclPermission.WRITE, AclSubjectType.LEVEL, "2");
        assertThat(can(null, "TEST_GROUP", "g2", AclPermission.READ)).isTrue();
        assertThat(can(null, "TEST_GROUP", "g2", AclPermission.WRITE)).isFalse();
        assertThat(can("acl-other", "TEST_GROUP", "g2", AclPermission.WRITE)).isTrue();
        assertThat(can("acl-blocked", "TEST_GROUP", "g2", AclPermission.WRITE)).isFalse();

        // A lower priority wins; at the same priority DENY beats ALLOW.
        rule("TEST_GROUP", "g2", AclPermission.WRITE, AclSubjectType.USER, String.valueOf(userId("acl-other")),
                AclEffect.DENY, 10);
        assertThat(can("acl-other", "TEST_GROUP", "g2", AclPermission.WRITE)).isFalse();
        assertThat(can("acl-member", "TEST_GROUP", "g2", AclPermission.WRITE)).isTrue();
        rule("TEST_GROUP", "g2", AclPermission.WRITE, AclSubjectType.GROUP, "ACL_WRITERS", AclEffect.DENY, 100);
        assertThat(can("acl-member", "TEST_GROUP", "g2", AclPermission.WRITE)).isFalse();
        rule("TEST_GROUP", "g2", AclPermission.WRITE, AclSubjectType.USER, String.valueOf(userId("acl-member")),
                AclEffect.ALLOW, 50);
        assertThat(can("acl-member", "TEST_GROUP", "g2", AclPermission.WRITE)).isTrue();
    }

    @Test
    void boardsFollowTheirGroupUntilTheyHaveRulesOfTheirOwn() {
        allow("TEST_GROUP", "g3", AclPermission.READ, AclSubjectType.LEVEL, "2");
        assertThat(can("acl-other", "TEST_BOARD", "g3.b1", AclPermission.READ)).isTrue();
        assertThat(can(null, "TEST_BOARD", "g3.b1", AclPermission.READ)).isFalse();
        assertThat(can("acl-other", "TEST_BOARD", "g3.b1", AclPermission.WRITE)).isFalse();

        allow("TEST_BOARD", "g3.b1", AclPermission.READ, AclSubjectType.GROUP, "ACL_WRITERS");
        assertThat(can("acl-other", "TEST_BOARD", "g3.b1", AclPermission.READ)).as("own rules replace the group's").isFalse();
        assertThat(can("acl-member", "TEST_BOARD", "g3.b1", AclPermission.READ)).isTrue();
        assertThat(can("acl-other", "TEST_BOARD", "g3.b2", AclPermission.READ)).as("other boards still inherit").isTrue();
    }

    @Test
    void aBoardWithAnyRuleNoLongerTakesOtherActionsFromItsGroup() {
        allow("TEST_GROUP", "g5", AclPermission.WRITE, AclSubjectType.LEVEL, "1");
        assertThat(can(null, "TEST_BOARD", "g5.b1", AclPermission.WRITE)).isTrue();

        // Checking only READ on the board's table leaves WRITE unchecked: denied, not the group's "everyone writes".
        allow("TEST_BOARD", "g5.b1", AclPermission.READ, AclSubjectType.LEVEL, "2");
        assertThat(can(null, "TEST_BOARD", "g5.b1", AclPermission.WRITE)).isFalse();
        assertThat(can("acl-other", "TEST_BOARD", "g5.b1", AclPermission.WRITE)).isFalse();
        assertThat(can("acl-other", "TEST_BOARD", "g5.b1", AclPermission.READ)).isTrue();
    }

    @Test
    void administratorSessionsCountAsEveryoneOnly() {
        allow("TEST_GROUP", "g6", AclPermission.READ, AclSubjectType.LEVEL, "2");
        allow("TEST_GROUP", "g6", AclPermission.WRITE, AclSubjectType.USER, String.valueOf(userId("acl-admin")));
        allow("TEST_GROUP", "g6", AclPermission.DELETE, AclSubjectType.LEVEL, "1");

        for (var admin : List.of("acl-admin", "acl-super")) {
            assertThat(can(admin, "TEST_GROUP", "g6", AclPermission.READ)).as(admin).isFalse();
            assertThat(can(admin, "TEST_GROUP", "g6", AclPermission.DELETE)).as(admin).isTrue();
        }
        assertThat(can("acl-admin", "TEST_GROUP", "g6", AclPermission.WRITE)).isFalse();
        assertThat(acl.subjectsOf(signedIn("acl-admin"))).containsExactly(AclSubject.level(1));
    }

    @Test
    void savingTheTableKeepsRulesItDoesNotShow() throws Exception {
        var path = "/api/admin/acl/TEST_GROUP/g7";
        var other = String.valueOf(userId("acl-other"));
        rule("TEST_GROUP", "g7", AclPermission.WRITE, AclSubjectType.USER, other, AclEffect.DENY, 10);
        var table = send(request(path, "acl-super", PASSWORD));
        assertThat(JsonPath.<Boolean>read(table.body(), "$.inherited")).as("a DENY rule is a rule of its own").isFalse();
        assertThat(JsonPath.<Integer>read(table.body(), "$.hiddenRules")).isEqualTo(1);

        var saved = sendJson("PUT", path, "acl-super", PASSWORD,
                "{\"grants\":[{\"subjectType\":\"LEVEL\",\"subjectKey\":\"2\",\"permission\":\"WRITE\"}]}");
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(saved.body(), "$.hiddenRules")).isEqualTo(1);
        assertThat(can("acl-member", "TEST_GROUP", "g7", AclPermission.WRITE)).isTrue();
        assertThat(can("acl-other", "TEST_GROUP", "g7", AclPermission.WRITE)).as("the DENY rule survived").isFalse();

        assertThat(sendJson("PUT", path, "acl-super", PASSWORD, "{\"grants\":[]}").statusCode()).isEqualTo(200);
        assertThat(can("acl-other", "TEST_GROUP", "g7", AclPermission.WRITE)).isFalse();
        assertThat(rules.findByResourceTypeAndResourceKey("TEST_GROUP", "g7")).hasSize(1);
    }

    @Test
    void rulesAboutSubjectsWithoutARowAreKeptAndCounted() throws Exception {
        allow("TEST_GROUP", "g10", AclPermission.READ, AclSubjectType.GROUP, "NO_SUCH_GROUP");
        var table = send(request("/api/admin/acl/TEST_GROUP/g10", "acl-super", PASSWORD));
        assertThat(JsonPath.<Integer>read(table.body(), "$.hiddenRules")).isEqualTo(1);
        assertThat(JsonPath.<List<String>>read(table.body(), "$.rows[*].subjectKey")).doesNotContain("NO_SUCH_GROUP");

        assertThat(sendJson("PUT", "/api/admin/acl/TEST_GROUP/g10", "acl-super", PASSWORD,
                "{\"grants\":[{\"subjectType\":\"LEVEL\",\"subjectKey\":\"2\",\"permission\":\"READ\"}]}").statusCode())
                .isEqualTo(200);
        assertThat(rules.findByResourceTypeAndResourceKey("TEST_GROUP", "g10")).extracting(AclPolicy::getSubjectKey)
                .containsExactlyInAnyOrder("NO_SUCH_GROUP", "2");
    }

    @Test
    void aTableWithThousandsOfRulesCanBeReplaced() {
        var many = IntStream.range(0, 2_000).mapToObj(i -> AclPolicy.allow("TEST_GROUP", "g11", AclPermission.READ,
                AclSubjectType.USER, String.valueOf(1_000_000 + i))).toList();
        rules.saveAll(many);
        var saved = new TransactionTemplate(transactionManager).execute(status -> rules.replaceDefaultAllow(
                rules.findByResourceTypeAndResourceKey("TEST_GROUP", "g11"),
                List.of(AclPolicy.allow("TEST_GROUP", "g11", AclPermission.READ, AclSubjectType.LEVEL, "2"))));
        assertThat(saved).hasSize(1);
        assertThat(rules.findByResourceTypeAndResourceKey("TEST_GROUP", "g11")).hasSize(1);
    }

    @Test
    void administratorsWithoutTheMenuCannotTellWhichResourcesExist() throws Exception {
        allow("TEST_GROUP", "g8", AclPermission.READ, AclSubjectType.LEVEL, "1");
        assertThat(send(request("/api/admin/acl/TEST_GROUP/g8", "acl-admin", PASSWORD)).statusCode()).isEqualTo(403);
        assertThat(send(request("/api/admin/acl/TEST_GROUP/x8", "acl-admin", PASSWORD)).statusCode()).isEqualTo(403);
        assertThat(sendJson("PUT", "/api/admin/acl/TEST_GROUP/x8", "acl-admin", PASSWORD, "{\"grants\":[]}")
                .statusCode()).isEqualTo(403);
    }

    @Test
    void misconfiguredResourceTypesFailAtStartup() {
        var nowhere = new TestResourceType("TEST_NOWHERE", "no-such-menu", key -> true, key -> Optional.empty());
        assertThatThrownBy(() -> new AclResourceTypes(List.of(nowhere), menus).checkAdminMenus())
                .isInstanceOf(IllegalArgumentException.class);
        var reserved = new TestResourceType(AdminMenuAccess.RESOURCE_TYPE, "settings", key -> true, key -> Optional.empty());
        assertThatThrownBy(() -> new AclResourceTypes(List.of(reserved), menus)).isInstanceOf(IllegalStateException.class);
        var twin = new TestResourceType("TEST_GROUP", "settings", key -> true, key -> Optional.empty());
        assertThatThrownBy(() -> new AclResourceTypes(List.of(twin, twin), menus)).isInstanceOf(IllegalStateException.class);
        var everyone = subjectSources.all().getFirst();
        assertThatThrownBy(() -> new AclSubjectSources(List.of(everyone, everyone))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void methodSecurityAsksTheAclThroughHasPermission() {
        allow("TEST_BOARD", "g4.b1", AclPermission.READ, AclSubjectType.USER, String.valueOf(userId("acl-member")));
        SecurityContextHolder.getContext().setAuthentication(signedIn("acl-member"));
        assertThat(probe.read("g4.b1")).isEqualTo("g4.b1");
        assertThatThrownBy(() -> probe.read("g4.b2")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> probe.fly("g4.b1")).as("a misspelt permission fails").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> probe.typo("g4.b1")).as("a misspelt type fails").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> probe.noType("g4.b1")).as("a missing type fails").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> probe.fly(null)).as("checked even without an id").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> probe.read(null)).as("no id answers no").isInstanceOf(AccessDeniedException.class);

        SecurityContextHolder.getContext().setAuthentication(signedIn("acl-other"));
        assertThatThrownBy(() -> probe.read("g4.b1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void administratorsEditTheTableOfAResourceWithTheirMenuPermission() throws Exception {
        var path = "/api/admin/acl/TEST_GROUP/g9";
        var table = send(request(path, "acl-super", PASSWORD));
        assertThat(table.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Boolean>read(table.body(), "$.inherited")).isTrue();
        assertThat(JsonPath.<List<String>>read(table.body(), "$.rows[*].label")).contains("누구나", "회원만 (레벨 2부터)", "레벨 10부터", "글쓴이", "지난그룹 (비활성)");

        var member = String.valueOf(userId("acl-member"));
        var saved = sendJson("PUT", path, "acl-super", PASSWORD, """
                {"grants":[{"subjectType":"GROUP","subjectKey":"ACL_WRITERS","permission":"READ"},
                           {"subjectType":"LEVEL","subjectKey":"2","permission":"WRITE"},
                           {"subjectType":"USER","subjectKey":"%s","permission":"DELETE"},
                           {"subjectType":"GROUP","subjectKey":"ACL_WRITERS","permission":"READ"}]}
                """.formatted(member));
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Boolean>read(saved.body(), "$.inherited")).isFalse();
        assertThat(JsonPath.<List<String>>read(saved.body(), "$.rows[?(@.subjectKey=='ACL_WRITERS')].granted[*]")).containsExactly("READ");
        assertThat(JsonPath.<List<String>>read(saved.body(), "$.rows[?(@.subjectType=='USER' && @.subjectKey=='" + member + "')].label"))
                .as("by nickname, not the username").containsExactly("권한회원");
        assertThat(can("acl-member", "TEST_GROUP", "g9", AclPermission.DELETE)).isTrue();
        var audit = lastAudit("ACL_UPDATE");
        assertThat(audit.get("target_id")).isEqualTo("TEST_GROUP:g9");
        assertThat(audit.get("detail")).isEqualTo("username=acl-super, added=GROUP:ACL_WRITERS:READ;LEVEL:2:WRITE;USER:"
                + member + ":DELETE, removed=-");

        for (var refused : List.of("{\"subjectType\":\"GROUP\",\"subjectKey\":\"NO_SUCH\",\"permission\":\"READ\"}",
                "{\"subjectType\":\"LEVEL\",\"subjectKey\":\"x\",\"permission\":\"READ\"}",
                "{\"subjectType\":\"LEVEL\",\"subjectKey\":\"11\",\"permission\":\"READ\"}",
                "{\"subjectType\":\"USER\",\"subjectKey\":\"abc\",\"permission\":\"READ\"}",
                "{\"subjectType\":\"ADMIN\",\"subjectKey\":\"1\",\"permission\":\"READ\"}",
                "{\"subjectType\":\"LEVEL\",\"subjectKey\":\"2\",\"permission\":\"DOWNLOAD\"}")) {
            assertThat(sendJson("PUT", path, "acl-super", PASSWORD, "{\"grants\":[" + refused + "]}").statusCode())
                    .as(refused).isEqualTo(400);
        }
        assertThat(can("acl-member", "TEST_GROUP", "g9", AclPermission.DELETE)).as("refused saves change nothing").isTrue();
        assertThat(send(request("/api/admin/acl/TEST_GROUP/x9", "acl-super", PASSWORD)).statusCode()).isEqualTo(404);
        assertThat(send(request("/api/admin/acl/NO_TYPE/g9", "acl-super", PASSWORD)).statusCode()).isEqualTo(404);

        // An administrator needs the owning menu's (here: settings) READ to view and MANAGE to save.
        assertThat(send(request(path, "acl-admin", PASSWORD)).statusCode()).isEqualTo(403);
        var admin = adminUserRepository.findByUser_Id(userId("acl-admin")).orElseThrow();
        allow(AdminMenuAccess.RESOURCE_TYPE, "settings", AclPermission.READ, AclSubjectType.ADMIN, String.valueOf(admin.getId()));
        assertThat(send(request(path, "acl-admin", PASSWORD)).statusCode()).isEqualTo(200);
        assertThat(sendJson("PUT", path, "acl-admin", PASSWORD, "{\"grants\":[]}").statusCode()).isEqualTo(403);
        allow(AdminMenuAccess.RESOURCE_TYPE, "settings", AclPermission.MANAGE, AclSubjectType.ADMIN, String.valueOf(admin.getId()));
        var cleared = sendJson("PUT", path, "acl-admin", PASSWORD, "{\"grants\":[]}");
        assertThat(cleared.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Boolean>read(cleared.body(), "$.inherited")).isTrue();
        assertThat(lastAudit("ACL_UPDATE").get("detail")).isEqualTo("username=acl-admin, added=-, "
                + "removed=GROUP:ACL_WRITERS:READ;LEVEL:2:WRITE;USER:" + member + ":DELETE");
        assertThat(can("acl-member", "TEST_GROUP", "g9", AclPermission.DELETE)).isFalse();
    }
}
