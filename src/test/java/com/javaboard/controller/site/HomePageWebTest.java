package com.javaboard.controller.site;

import com.javaboard.controller.app.board.AppEditorPageController;
import com.javaboard.controller.popup.PopupController;
import com.javaboard.controller.turnstile.AppChallengeController;
import com.javaboard.controller.turnstile.ChallengeController;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Year;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The home page put together from the site layout and its fragments (header, sidebar, footer), and the sidebar card
 * switching from the login card to the profile card once signed in. Usernames start with "home-".
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HomePageWebTest extends WebIntegrationTest {

    private static final String PASSWORD = "Home!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserGroupRepository groupRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ServiceTimeZone serviceTimeZone;

    @Autowired
    private ApplicationContext context;

    @BeforeAll
    void seedAccounts() {
        if (userRepository.findByUsername("home-member").isPresent()) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            var member = userRepository.save(new User("home-member", passwordEncoder.encode(PASSWORD)));
            entityManager.persist(new UserProfile(member, "홈회원"));
            var active = groupRepository.save(new UserGroup("HOME_ACTIVE", "홈활성그룹", null));
            var inactive = new UserGroup("HOME_OFF", "홈비활성그룹", null);
            inactive.setIsActive(false);
            groupRepository.save(inactive);
            entityManager.persist(new UserGroupMember(member, active));
            entityManager.persist(new UserGroupMember(member, inactive));
            adminUserRepository.save(new AdminUser(
                    userRepository.save(new User("home-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
        });
    }

    @Test
    void theHomePageIsOpenAndAssembledFromTheLayoutAndItsFragments() throws Exception {
        var page = get(browser(), "/");
        assertThat(page.statusCode()).isEqualTo(200);
        var html = page.body();
        // Header, then the content and the sidebar in the two-column grid, then the footer, in one document.
        assertThat(html).satisfies(inOrder("<html lang=\"ko\" data-theme=\"javaboard\">", "<meta name=\"viewport\"", "/site-ui/site-",
                "/site-ui/common-", "id=\"site-header\"",
                "id=\"site-columns\"", "grid-cols-1", "lg:grid-cols-4", "id=\"site-main-column\"", "lg:col-span-3",
                "id=\"recent-posts\"", "id=\"site-sidebar-column\"", "lg:col-span-1", "id=\"site-sidebar\"", "id=\"site-footer\""));
        assertThat(html).containsOnlyOnce("<html").containsOnlyOnce("<body").containsOnlyOnce("id=\"site-header\"");
        // Board widgets and recent posts are covered by BoardArticleTest.
    }

    @Test
    void visitorsSeeTheLoginCardWithSignUp() throws Exception {
        var html = get(browser(), "/").body();
        assertThat(html).contains("id=\"login-card\"", "href=\"/login\"", "href=\"/register\"")
                // Recovery needs mail, which this test has none of: it is left out rather than shown as "준비 중".
                .doesNotContain("아이디·비밀번호 찾기", "(준비 중)").doesNotContain("id=\"profile-card\"", "action=\"/logout\"", "javaboard 로그인");
        var card = html.substring(html.indexOf("id=\"login-card\""), html.indexOf("</section>", html.indexOf("id=\"login-card\"")));
        assertThat(card).containsPattern(">\\s*로그인\\s*</a>");
    }

    @Test
    void withoutConfiguredSnsProvidersNoSnsButtonsAreShown() throws Exception {
        for (var path : new String[] {"/", "/login", "/register"}) {
            assertThat(get(browser(), path).body()).as(path).doesNotContain("social-login", "/oauth2/authorization/");
        }
        // A provider that is not configured is like any unknown address: no redirect to it, no server error.
        var start = get(browser(), "/oauth2/authorization/naver");
        assertThat(start.statusCode()).isLessThan(500);
        assertThat(start.headers().firstValue(HttpHeaders.LOCATION).orElse("")).doesNotContain("naver.com");
    }

    @Test
    void visitorsHaveOnlyTheLogoInTheHeaderAndTheBarOfAPhoneLeadsToSigningIn() throws Exception {
        var html = get(browser(), "/").body();
        var header = html.substring(html.indexOf("id=\"site-header\""), html.indexOf("</header>"));
        assertThat(header).containsOnlyOnce("href=\"/\"").contains("Javaboard")
                .doesNotContain("href=\"/login\"", "href=\"/register\"", "회원가입", ">홈<", "게시판", "id=\"menu-toggle\"", "id=\"mobile-menu\"");
        assertThat(phoneBar(html)).satisfies(inOrder("href=\"/\" aria-current=\"page\"", "href=\"/login\""))
                .doesNotContain("message-link", "notification-link", "href=\"/my\"");
        assertThat(html).containsOnlyOnce("href=\"/register\"").doesNotContain("더 안전하고 편리하게");
    }

    /** The bar at the bottom of a phone (fragments/phone-bar). */
    private static String phoneBar(String html) {
        return html.substring(html.indexOf("id=\"phone-bar\""), html.indexOf("</nav>", html.indexOf("id=\"phone-bar\"")));
    }

    @Test
    void signedInMembersSeeTheirProfileCardWithActiveGroups() throws Exception {
        var client = browser();
        loginMember(client, "home-member", PASSWORD);
        var html = get(client, "/").body();
        assertThat(html).contains("id=\"profile-card\"", "홈회원", "home-member", "홈활성그룹", "href=\"/my\"",
                "action=\"/logout\"").doesNotContain("id=\"login-card\"", "홈비활성그룹", "href=\"/admin/dashboard\"",
                "profile-admin");
        // The account links are only on the sidebar card; the bar of a phone has them in the order of the app's.
        var header = html.substring(html.indexOf("id=\"site-header\""), html.indexOf("</header>"));
        assertThat(header).doesNotContain("id=\"menu-toggle\"", "id=\"mobile-menu\"", "href=\"/my\"",
                "action=\"/logout\"", "href=\"/login\"", ">홈<", "게시판");
        assertThat(phoneBar(html)).satisfies(inOrder("href=\"/\"", "href=\"/notifications\"", "href=\"/messages", "href=\"/my\""))
                .doesNotContain("href=\"/login\"");
    }

    @Test
    void administratorsSeeTheAdminPortalInsteadOfTheMemberPage() throws Exception {
        var client = browser();
        login(client, "home-admin", PASSWORD);
        var html = get(client, "/").body();
        // No profile row: the card falls back to the username.
        assertThat(html).contains("id=\"profile-card\"", "home-admin", "관리자 포털", "href=\"/admin/dashboard\"")
                .doesNotContain("href=\"/my\"", "id=\"login-card\"");
        // "관리자" sits on the name line, beside the level.
        assertThat(html.indexOf("profile-admin")).isPositive().isLessThan(html.indexOf("profile-nickname"));
    }

    @Test
    void signingOutBringsTheLoginCardBack() throws Exception {
        var client = browser();
        loginMember(client, "home-member", PASSWORD);
        assertThat(get(client, "/").body()).contains("id=\"profile-card\"");
        var logout = submitForm(client, "/", "/logout", Map.of());
        assertThat(logout.statusCode()).isEqualTo(302);
        assertThat(get(client, "/").body()).contains("id=\"login-card\"").doesNotContain("id=\"profile-card\"");
    }

    @Test
    void theFooterShowsTheServiceTimeZoneAndYearButNoServerDetails() throws Exception {
        var html = get(browser(), "/").body();
        var zone = serviceTimeZone.zone();
        assertThat(html).contains("서비스 시간대 <span>" + zone.getId() + "</span>", "&copy; <span>" + Year.now(zone) + "</span>",
                "이용약관", "개인정보처리방침");
        // The current time is the browser's to fill in (site-ui/common.js), so the page does not change each second.
        assertThat(html).contains("data-zone=\"" + zone.getId() + "\"");
        assertThat(html).doesNotContainIgnoringCase("tomcat").doesNotContain("Java 25", System.getProperty("os.name"));
    }

    @Test
    void everySitePageControllerIsMarkedSoItGetsTheLayoutValues() {
        var pages = context.getBeansWithAnnotation(Controller.class).values().stream()
                .map(bean -> ClassUtils.getUserClass(bean.getClass()))
                .filter(type -> type.getPackageName().startsWith("com.javaboard.controller"))
                .filter(type -> !type.getPackageName().startsWith("com.javaboard.controller.admin"))
                .filter(type -> !type.isAnnotationPresent(RestController.class))
                // The Turnstile check page, the popup window and the app's editor page stand alone: no layout, visitor
                // count or site-wide check of their own.
                .filter(type -> type != ChallengeController.class && type != AppChallengeController.class && type != PopupController.class
                        && type != AppEditorPageController.class)
                // The footer's contents alone draw no layout either, and must not count as a visit.
                .filter(type -> type != SiteFooterController.class && type != AdminThemeController.class)
                .toList();
        assertThat(pages).hasSizeGreaterThanOrEqualTo(3)
                .allSatisfy(type -> assertThat(type.isAnnotationPresent(SitePage.class)).as(type.getName()).isTrue());
    }

    @Test
    void theFormPagesShareTheHeaderAndFooter() throws Exception {
        var html = get(browser(), "/register").body();
        assertThat(html).satisfies(inOrder("id=\"site-header\"", "회원가입", "id=\"site-footer\""))
                .doesNotContain("id=\"site-sidebar\"");
    }
}
