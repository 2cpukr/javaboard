package com.javaboard.service.acl;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.DatabaseUserDetailsService;
import com.javaboard.support.WebIntegrationTest;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * How many database statements the permission checks cost, so they stay flat as menus, resources and rules grow:
 * an administrator's menu rules are read once per request, a list of resources is decided with one rules query per
 * inheritance level, and a permission table reads its members in one query.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Import(MemberAclTest.Resources.class)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector="
        + "com.javaboard.service.acl.AclQueryCountTest$Counter")
class AclQueryCountTest extends WebIntegrationTest {

    private static final String PASSWORD = "Count!pass1";

    /** Counts the statements of pages and calls; the scheduled jobs run beside them on their own threads. */
    public static class Counter implements StatementInspector {

        private static final AtomicLong COUNT = new AtomicLong();

        @Override
        public String inspect(String sql) {
            if (!Thread.currentThread().getName().startsWith("scheduling-")) {
                COUNT.incrementAndGet();
            }
            return sql;
        }
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserGroupRepository groupRepository;

    @Autowired
    private UserGroupMemberRepository membershipRepository;

    @Autowired
    private DatabaseUserDetailsService userDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MemberAclService acl;

    @Autowired
    private AclRuleService ruleService;

    private User member;

    @BeforeAll
    void seed() {
        var hash = passwordEncoder.encode(PASSWORD);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User("count-admin", hash)), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(userRepository.save(new User("count-super", hash)), AdminRole.SUPER_ADMIN));
        member = userRepository.save(new User("count-member", hash));
        membershipRepository.save(new UserGroupMember(member, groupRepository.save(new UserGroup("COUNT_GROUP", "세기그룹", null))));
        IntStream.range(0, 30).forEach(i -> userRepository.save(new User("count-user-" + i, hash)));
    }

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
        aclPolicyRepository.deleteAll(aclPolicyRepository.findAll().stream()
                .filter(rule -> rule.getResourceType().startsWith("TEST_")).toList());
    }

    private interface Action {
        void run() throws Exception;
    }

    private long statements(Action action) throws Exception {
        long before = Counter.COUNT.get();
        action.run();
        return Counter.COUNT.get() - before;
    }

    private Authentication signedIn(String username) {
        var principal = userDetailsService.loadUserByUsername(username);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    @Test
    void anAdministratorsMenuRulesCostOneQueryPerPageWhateverTheSidebarShows() throws Exception {
        long[] pages = new long[2];
        var users = List.of("count-admin", "count-super");
        for (int i = 0; i < users.size(); i++) {
            var client = browser();
            login(client, users.get(i), PASSWORD);
            get(client, "/admin/settings");
            pages[i] = statements(() -> assertThat(get(client, "/admin/settings").statusCode()).isEqualTo(200));
        }
        assertThat(pages[0]).as("an administrator's page costs one query more than a super administrator's")
                .isEqualTo(pages[1] + 1);
    }

    @Test
    void aListOfBoardsIsDecidedWithOneRulesQueryPerInheritanceLevel() throws Exception {
        aclPolicyRepository.save(AclPolicy.allow("TEST_GROUP", "c1", AclPermission.READ, AclSubjectType.GROUP, "COUNT_GROUP"));
        aclPolicyRepository.save(AclPolicy.allow("TEST_BOARD", "c2.b0", AclPermission.READ, AclSubjectType.LEVEL, "2"));
        var boards = IntStream.range(0, 40).mapToObj(i -> (i % 2 == 0 ? "c1" : "c2") + ".b" + i).toList();
        var auth = signedIn("count-member");

        var allowed = new HashSet<String>();
        // Member status and groups (2), the boards' rules (1), then their groups' rules (1).
        assertThat(statements(() -> allowed.addAll(acl.allowedKeys(auth, "TEST_BOARD", boards, AclPermission.READ))))
                .isEqualTo(4);
        assertThat(allowed).containsExactlyInAnyOrderElementsOf(boards.stream().filter(key -> key.startsWith("c1")).toList());

        // Within one request the member's status and groups are read once for every check.
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        acl.hasPermission(auth, "TEST_BOARD", "c1.b0", AclPermission.READ);
        assertThat(statements(() -> acl.hasPermission(auth, "TEST_BOARD", "c1.b2", AclPermission.READ))).isEqualTo(2);
    }

    @Test
    void aPermissionTableReadsItsMembersInOneQuery() throws Exception {
        var resource = new AclResourceRef("TEST_GROUP", "gc9");
        var ids = userRepository.findAll().stream().filter(user -> user.getUsername().startsWith("count-user-"))
                .map(user -> String.valueOf(user.getId())).toList();
        aclPolicyRepository.save(AclPolicy.allow("TEST_GROUP", "gc9", AclPermission.READ, AclSubjectType.USER, ids.getFirst()));
        var auth = signedIn("count-super");
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            long one = statements(() -> ruleService.matrix(resource));
            ids.stream().skip(1).forEach(id -> aclPolicyRepository.save(
                    AclPolicy.allow("TEST_GROUP", "gc9", AclPermission.READ, AclSubjectType.USER, id)));
            assertThat(statements(() -> ruleService.matrix(resource))).as("30 member rows").isEqualTo(one);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
