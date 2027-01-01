package com.javaboard.controller.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.security.social.SocialLoginSettings;
import com.javaboard.service.member.SignupGroups;
import com.javaboard.service.settings.SiteSettingRegistry;
import com.javaboard.service.member.recovery.AccountRecoveryService;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.SocialWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import com.javaboard.domain.member.UserProfile;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.support.TransactionTemplate;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * SNS sign-up, sign-in and links through the real OAuth 2.0 / OpenID Connect flow, against {@link FakeSocialServer}
 * standing in for Naver, Kakao, Google and Apple (each answering in its own format). Usernames, emails and provider ids
 * are distinct per test.
 */
class SocialLoginWebTest extends SocialWebTest {

    private static final String PASSWORD = "Member!pass1";
    /** Rows of 내 정보, opened. */
    private static final String SOCIAL_ROW = "/my/profile?edit=social";
    private static final String MEMBER_PAGE = "/register/social/member";
    private static final String USERNAME_ROW = "/my/profile?edit=username";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private UserOAuthAccountRepository links;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserGroupRepository groupRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AccountRecoveryService accountRecovery;

    @Autowired
    private SiteSettingRepository settings;

    @Autowired
    private SiteSettingRegistry settingRegistry;

    /**
     * A new SNS user's whole sign-up: the provider's answer always leads to the sign-up page, sent back with what the
     * provider shared and both agreements. Returns where the site sends the browser after it.
     */
    private String signUpWith(HttpClient browser, String provider, FakeSocialServer.User user) throws Exception {
        assertThat(signInWith(browser, provider, user)).isEqualTo("/register/social");
        return location(submitForm(browser, "/register/social", "/register/social", socialSignUp(user.nickname(), user.email())));
    }

    private static FakeSocialServer.User user(String id, String email, String nickname) {
        return new FakeSocialServer.User(id, email, nickname);
    }

    private User memberWithPassword(String username) {
        var user = userRepository.save(new User(username, passwordEncoder.encode(PASSWORD)));
        transactionTemplate.executeWithoutResult(status -> {
            var profile = new UserProfile(user, username + "-nick");
            profile.setEmail(username + "@example.com");
            entityManager.persist(profile);
        });
        return user;
    }

    private User userByEmail(String email) {
        var id = jdbcTemplate.queryForObject("SELECT user_id FROM user_profiles WHERE email = ?", Long.class, email);
        return userRepository.findById(id).orElseThrow();
    }

    private boolean emailVerified(User member) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT email_verified FROM user_profiles WHERE user_id = ?",
                Boolean.class, member.getId()));
    }

    private long userCount() {
        return userRepository.count();
    }

    /** Saves an SNS provider's admin setting straight to the table, as the settings screen would store it. */
    private void allow(String provider, String value) {
        var setting = settings.findById(SocialLoginSettings.key(provider)).orElseThrow();
        setting.setSettingValue(value);
        settings.saveAndFlush(setting);
    }

    @Test
    void everyProviderHasAnAdminSettingThatIsSeededOn() {
        for (var provider : new String[] {"naver", "kakao", "google", "apple"}) {
            var key = "social." + provider + ".enabled";
            var definition = settingRegistry.find(key).orElseThrow();
            assertThat(definition.valueType()).isEqualTo("BOOLEAN");
            assertThat(definition.normalize("yes")).as("only true or false").isEmpty();
            var seeded = settings.findById(key).orElseThrow();
            assertThat(seeded.getSettingValue()).isEqualTo("true");
            assertThat(seeded.getValueType()).isEqualTo("BOOLEAN");
        }
        assertThat(settings.findById("social.naver.enabled").orElseThrow().getDescription()).contains("네이버");
    }

    @Test
    void aProviderTurnedOffByAdministratorsIsNeitherOfferedNorStartedUntilTurnedOnAgain() throws Exception {
        allow("kakao", "false");
        try {
            for (var path : new String[] {"/login", "/register"}) {
                var html = get(browser(), path).body();
                assertThat(html).as(path).contains("href=\"/oauth2/authorization/naver")
                        .doesNotContain("href=\"/oauth2/authorization/kakao", "카카오로");
            }
            var start = send(htmlRequest("/oauth2/authorization/kakao").GET());
            assertThat(start.headers().firstValue(HttpHeaders.LOCATION).orElse(""))
                    .as("no sign-in is started at the provider").doesNotStartWith(PROVIDERS.baseUrl());

            var member = browser();
            memberWithPassword("social-off-member");
            loginMember(member, "social-off-member", PASSWORD);
            confirmIdentity(member, PASSWORD);
            var page = get(member, "/my/profile").body();
            assertThat(page).contains("id=\"social-naver\"").doesNotContain("id=\"social-kakao\"");
        } finally {
            allow("kakao", "true");
        }
        assertThat(get(browser(), "/login").body()).contains("href=\"/oauth2/authorization/kakao\"");
        assertThat(signUpWith(browser(), "kakao", user("770001", "kakao.back.on@example.com", "다시켜짐")))
                .isEqualTo("/");
    }

    @Test
    void allProvidersTurnedOffHideTheSnsSection() throws Exception {
        var all = new String[] {"naver", "kakao", "google", "apple"};
        try {
            for (var provider : all) {
                allow(provider, "false");
            }
            assertThat(get(browser(), "/login").body()).doesNotContain("또는 SNS 계정으로", "/oauth2/authorization/");
        } finally {
            for (var provider : all) {
                allow(provider, "true");
            }
        }
    }

    @Test
    void theLoginAndSignUpPagesOfferTheConfiguredProvidersButTheSidebarCardDoesNot() throws Exception {
        for (var path : new String[] {"/login", "/register"}) {
            var html = get(browser(), path).body();
            // The sign-up page's buttons say so: an account that is a member's already is told before it signs in.
            var end = path.equals("/register") ? "?join=true\"" : "\"";
            assertThat(html).as(path).contains("href=\"/oauth2/authorization/naver" + end,
                    "href=\"/oauth2/authorization/kakao" + end, "href=\"/oauth2/authorization/google" + end,
                    "href=\"/oauth2/authorization/apple" + end, "social-naver", "social-kakao", "social-google", "social-apple");
        }
        assertThat(get(browser(), "/login").body()).contains("aria-label=\"네이버로 로그인\"", "aria-label=\"애플로 로그인\"");
        // Signing up with an SNS account comes first, then the form.
        assertThat(get(browser(), "/register").body())
                .satisfies(inOrder("카카오로 가입", ">또는<", "아이디로 가입", "id=\"username\""));
        // The sidebar login card only links to the login page, where the SNS buttons are.
        var home = get(browser(), "/").body();
        assertThat(home).contains("id=\"login-card\"", "href=\"/login\"")
                .doesNotContain("social-login", "/oauth2/authorization/");
        var css = get(browser(), "/site-ui/site.css").body();
        assertThat(css).contains(".social-naver{background-color:#03c75a", ".social-kakao{background-color:#fee500",
                ".social-apple{background-color:#000");
    }

    @Test
    void aNewNaverUserSignsUpAfterAgreeingWithAGeneratedUsernameAndSignsInAgainLater() throws Exception {
        var group = groupRepository.findAll().stream().filter(candidate -> SignupGroups.CODE.equals(candidate.getCode()))
                .findFirst().orElseGet(() -> groupRepository.save(new UserGroup(SignupGroups.CODE, "개인", null)));
        var naver = user("naver-1001", "Naver.New@Example.com", "네이버새회원");
        var browser = browser();

        // Even with everything the provider shared, the sign-up page asks for the required agreements.
        var users = userCount();
        assertThat(signInWith(browser, "naver", naver)).isEqualTo("/register/social");
        var page = get(browser, "/register/social").body();
        assertThat(page).contains("value=\"naver.new@example.com\"", "value=\"네이버새회원\"", "id=\"agreeAll\"",
                "id=\"agreeTerms\"", "id=\"agreeCollection\"", "href=\"/legal/terms\"", "href=\"/legal/privacy\"");
        var withoutAgreements = new LinkedHashMap<String, String>();
        withoutAgreements.put("nickname", "네이버새회원");
        withoutAgreements.put("email", "naver.new@example.com");
        var refused = submitForm(browser, "/register/social", "/register/social", withoutAgreements);
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("이용약관에 동의해 주세요.", "개인정보 수집·이용에 동의해 주세요.");
        assertThat(userCount()).isEqualTo(users);

        var before = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        assertThat(location(submitForm(browser, "/register/social", "/register/social",
                socialSignUp("네이버새회원", "naver.new@example.com")))).isEqualTo("/");

        var member = userByEmail("naver.new@example.com");
        assertThat(jdbcTemplate.queryForObject("SELECT provider_email FROM user_oauth_accounts WHERE user_id = ?", String.class,
                member.getId())).as("the SNS copy of the email is kept masked").matches("(?i)nav\\*{6}@example\\.com");
        assertThat(member.getTermsAgreedAt()).isAfterOrEqualTo(before);
        assertThat(jdbcTemplate.queryForObject("SELECT agreed FROM user_consents WHERE user_id = ? AND consent_type = ?",
                Boolean.class, member.getId(), "collection")).isTrue();
        assertThat(member.getUsername()).matches("naver_[a-z0-9]{8}");
        assertThat(emailVerified(member)).as("Naver vouches only for its own @naver.com mailbox").isFalse();
        assertThat(member.hasPassword()).isFalse();
        assertThat(member.getUsernameGenerated()).isTrue();
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_group_members WHERE user_id = ? AND group_id = ?",
                Long.class, member.getId(), group.getId())).isEqualTo(1);
        var link = links.findByProviderAndProviderUserId("naver", "naver-1001").orElseThrow();
        assertThat(link.getUser().getId()).isEqualTo(member.getId());
        assertThat(link.getLastLoginAt()).isNotNull();
        var home = get(browser, "/").body();
        assertThat(home).contains("id=\"profile-card\"", "네이버새회원", member.getUsername());
        assertThat(lastAudit("MEMBER_SOCIAL_REGISTER")).containsEntry("user_id", member.getId())
                .containsEntry("detail", "username=" + member.getUsername() + ", provider=naver");
        assertThat(lastAudit("SOCIAL_LOGIN_SUCCESS")).containsEntry("user_id", member.getId())
                .containsEntry("detail", "provider=naver").containsEntry("path", "/login/oauth2/code/{provider}");
        // The session keeps working on later requests (the guard's fingerprint of an account without a password).
        assertThat(get(browser, "/my/profile").statusCode()).isEqualTo(200);

        users = userCount();
        var again = browser();
        assertThat(signInWith(again, "naver", naver)).isEqualTo("/");
        assertThat(userCount()).isEqualTo(users);
        assertThat(get(again, "/").body()).contains("네이버새회원");
        // An account without a password cannot sign in with the username form.
        assertThat(loginRedirect(browser(), member.getUsername(), "Anything!1")).isEqualTo("/login?error=true");
    }

    /** Pressing "○○로 가입" with an account that is a member's already (사용자 결정 2027-01-01). */
    @Test
    void theSignUpPagesButtonsSayThatAnAccountIsAMembersAlreadyBeforeSigningIn() throws Exception {
        for (var provider : new String[][] {{"naver", "네이버"}, {"kakao", "카카오"}, {"google", "구글"}, {"apple", "애플"}}) {
            var id = provider[0];
            var member = user("7300" + id.length(), "already." + id + "@example.com", "이미" + provider[1]);
            var join = "/oauth2/authorization/" + id + "?join=true";
            var joining = browser();
            PROVIDERS.nextUser(id, member);
            assertThat(finishAtProvider(joining, join)).as(id + ", new").isEqualTo("/register/social");
            assertThat(get(joining, "/register/social").body()).contains("social-" + id, provider[1] + " 계정으로 가입",
                    "처음 오신 " + provider[1] + " 계정이라 새로 가입합니다.");
            assertThat(location(submitForm(joining, "/register/social", "/register/social",
                    socialSignUp("이미" + provider[1], member.email())))).isEqualTo("/");

            var browser = browser();
            PROVIDERS.nextUser(id, member);
            assertThat(finishAtProvider(browser, join)).as(id + ", a member's").isEqualTo(MEMBER_PAGE);
            assertThat(get(browser, "/").body()).as("not signed in yet").contains("id=\"login-card\"");
            assertThat(get(browser, MEMBER_PAGE).body()).contains("social-" + id, "이미 가입한 " + provider[1] + " 계정입니다",
                    ">이미" + provider[1] + "<", " 가입</p>", "로그인하기").doesNotContain(member.email());
            assertThat(location(submitForm(browser, MEMBER_PAGE, MEMBER_PAGE, Map.of()))).isEqualTo("/");
            assertThat(get(browser, "/").body()).contains("id=\"profile-card\"", "이미" + provider[1]);
            assertThat(lastAudit("SOCIAL_LOGIN_SUCCESS")).containsEntry("detail", "provider=" + id);
            assertThat(location(get(browser(), MEMBER_PAGE))).as("nobody waits").isEqualTo("/login?error=social-expired");
        }
    }

    @Test
    void theMemberPageCanBeLeftAndTheLoginPagesButtonsStillSignInAtOnce() throws Exception {
        var naver = user("naver-7400", "left.member@example.com", "그만둔회원");
        assertThat(signUpWith(browser(), "naver", naver)).isEqualTo("/");
        var browser = browser();
        var join = "/oauth2/authorization/naver?join=true";
        PROVIDERS.nextUser("naver", naver);
        assertThat(finishAtProvider(browser, join)).isEqualTo(MEMBER_PAGE);
        assertThat(location(submitForm(browser, MEMBER_PAGE, "/login/social/cancel", Map.of()))).startsWith("/login");
        assertThat(location(get(browser, MEMBER_PAGE))).isEqualTo("/login?error=social-expired");
        assertThat(get(browser, "/").body()).contains("id=\"login-card\"");

        // Someone who turned back at the provider and then uses the login page is not told.
        assertThat(browser.send(htmlRequest(join).GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(302);
        assertThat(signInWith(browser, "naver", naver)).isEqualTo("/");

        // A blocked member is refused at once, without the nickname, also when blocked while the page is open.
        var open = browser();
        PROVIDERS.nextUser("naver", naver);
        assertThat(finishAtProvider(open, join)).isEqualTo(MEMBER_PAGE);
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE id = ?", userByEmail("left.member@example.com").getId());
        assertThat(location(submitForm(open, MEMBER_PAGE, MEMBER_PAGE, Map.of()))).isEqualTo("/login?error=social-unavailable");
        PROVIDERS.nextUser("naver", naver);
        assertThat(finishAtProvider(browser(), join)).isEqualTo("/login?error=social-unavailable");
    }

    /** So a member who later leaves the SNS can still recover the account by mail (사용자 결정 2026-12-21). */
    @Test
    void anEmailTheProviderVouchedForIsSavedAsVerifiedUnlessTheMemberTypedAnother() throws Exception {
        assertThat(signUpWith(browser(), "kakao", user("2101", "kakao.vouched@example.com", "카카오확인"))).isEqualTo("/");
        var kakao = userByEmail("kakao.vouched@example.com");
        assertThat(emailVerified(kakao)).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at FROM user_profiles WHERE user_id = ?",
                Instant.class, kakao.getId())).isNotNull();
        assertThat(signUpWith(browser(), "google", user("google-2102", "google.vouched@example.com", "구글확인"))).isEqualTo("/");
        assertThat(emailVerified(userByEmail("google.vouched@example.com"))).isTrue();
        assertThat(signUpWith(browser(), "naver", user("naver-2103", "own.mailbox@naver.com", "네이버메일함"))).isEqualTo("/");
        assertThat(emailVerified(userByEmail("own.mailbox@naver.com"))).isTrue();

        // Another SNS with that email cannot link without a password; the page points to recovery while mail works.
        var other = browser();
        assertThat(signInWith(other, "google", user("google-2105", "kakao.vouched@example.com", "구글같은메일")))
                .isEqualTo("/login/social/link");
        var refused = get(other, "/login/social/link").body();
        assertThat(refused).contains("id=\"link-refused\"");
        assertThat(refused.contains("id=\"link-recover\"")).isEqualTo(accountRecovery.available());

        var browser = browser();
        assertThat(signInWith(browser, "google", user("google-2104", "shared@example.com", "구글다른메일"))).isEqualTo("/register/social");
        assertThat(location(submitForm(browser, "/register/social", "/register/social",
                socialSignUp("구글다른메일", "typed.instead@example.com")))).isEqualTo("/");
        assertThat(emailVerified(userByEmail("typed.instead@example.com"))).isFalse();
    }

    @Test
    void kakaoWithoutAnEmailAsksForTheMissingDetailsFirst() throws Exception {
        var browser = browser();
        assertThat(signInWith(browser, "kakao", user("2002", null, "카카오회원"))).isEqualTo("/register/social");
        // Nothing is signed in or created yet.
        assertThat(get(browser, "/").body()).contains("id=\"login-card\"");
        var page = get(browser, "/register/social");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("카카오", "value=\"카카오회원\"", "아이디는 자동으로 만들어지며");

        var invalid = new LinkedHashMap<String, String>();
        invalid.put("nickname", "카카오회원");
        invalid.put("email", "not-an-email");
        var answer = submitForm(browser, "/register/social", "/register/social", invalid);
        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.body()).contains("올바른 이메일 형식이 아닙니다.");

        assertThat(location(submitForm(browser, "/register/social", "/register/social",
                socialSignUp("카카오회원", "kakao.member@example.com")))).isEqualTo("/");
        var member = userByEmail("kakao.member@example.com");
        assertThat(member.getUsername()).startsWith("kakao_");
        assertThat(emailVerified(member)).as("an email the member typed is not one Kakao checked").isFalse();
        assertThat(get(browser, "/").body()).contains("카카오회원");
        assertThat(links.findByProviderAndProviderUserId("kakao", "2002")).isPresent();
        // The waiting sign-up is gone once used.
        assertThat(location(get(browser, "/register/social"))).isEqualTo("/login?error=social-expired");
    }

    @Test
    void aTakenNicknameIsLeftForTheMemberToChoose() throws Exception {
        memberWithPassword("nick-owner");
        var browser = browser();
        assertThat(signInWith(browser, "naver", user("naver-1003", "naver.nick@example.com", "nick-owner-nick")))
                .isEqualTo("/register/social");
        var page = get(browser, "/register/social").body();
        assertThat(page).contains("value=\"naver.nick@example.com\"").doesNotContain("value=\"nick-owner-nick\"");
    }

    @Test
    void googleWithTheEmailOfAnExistingAccountLinksAfterItsPassword() throws Exception {
        var existing = memberWithPassword("google-owner");
        var google = user("google-sub-1", "google-owner@example.com", "구글이름");
        var browser = browser();
        var users = userCount();

        assertThat(signInWith(browser, "google", google)).isEqualTo("/login/social/link");
        var page = get(browser, "/login/social/link").body();
        assertThat(page).contains("구글", "goo*********", "연동하고 로그인").doesNotContain("google-owner<");

        var wrong = submitForm(browser, "/login/social/link", "/login/social/link", Map.of("password", "Wrong!pass9"));
        assertThat(wrong.statusCode()).isEqualTo(200);
        assertThat(wrong.body()).contains("비밀번호가 올바르지 않습니다.");
        assertThat(lastAudit("LOGIN_FAILURE")).containsEntry("path", "/login/social/link").containsEntry("detail", "BAD_CREDENTIALS");
        assertThat(links.findByProviderAndProviderUserId("google", "google-sub-1")).isEmpty();

        assertThat(location(submitForm(browser, "/login/social/link", "/login/social/link", Map.of("password", PASSWORD))))
                .isEqualTo("/");
        assertThat(userCount()).isEqualTo(users);
        assertThat(links.findByProviderAndProviderUserId("google", "google-sub-1").orElseThrow().getUser().getId())
                .isEqualTo(existing.getId());
        assertThat(get(browser, "/").body()).contains("google-owner-nick");
        assertThat(lastAudit("MEMBER_SOCIAL_LINK")).containsEntry("user_id", existing.getId())
                .containsEntry("detail", "username=google-owner, provider=google");

        // Next time Google signs in straight away.
        assertThat(signInWith(browser(), "google", google)).isEqualTo("/");
    }

    @Test
    void anAdministratorsEmailIsNeverLinkedOrSignedIntoThroughSns() throws Exception {
        var admin = memberWithPassword("sns-admin");
        // The super administrator is an administrator only (other administrators are members too and link as members).
        adminUserRepository.save(new AdminUser(admin, AdminRole.SUPER_ADMIN));
        var browser = browser();
        assertThat(signInWith(browser, "google", user("google-sub-admin", "sns-admin@example.com", "관리자"))).isEqualTo("/login/social/link");
        var page = get(browser, "/login/social/link").body();
        assertThat(page).contains("관리자 계정에는 SNS를 연동할 수 없습니다.").doesNotContain("연동하고 로그인");
        var refused = submitForm(browser, "/login/social/link", "/login/social/link", Map.of("password", PASSWORD));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(links.findByProviderAndProviderUserId("google", "google-sub-admin")).isEmpty();

        // Even a link made some other way does not sign an administrator in.
        jdbcTemplate.update("INSERT INTO user_oauth_accounts (user_id, provider, provider_user_id, connected_at) "
                + "VALUES (?, 'kakao', '9009', CURRENT_TIMESTAMP)", admin.getId());
        assertThat(signInWith(browser(), "kakao", user("9009", null, "관리자"))).isEqualTo("/login?error=social-unavailable");
    }

    @Test
    void appleAnswersWithAFormPostAndASignedClientSecret() throws Exception {
        var browser = browser();
        assertThat(signInWith(browser, "apple", user("apple-sub-1", "relay123@privaterelay.appleid.com", null)))
                .isEqualTo("/register/social");
        assertThat(PROVIDERS.lastAuthorization("apple")).containsEntry("response_mode", "form_post")
                .containsKey("nonce");
        assertThat(PROVIDERS.lastAuthorization("apple").get("scope")).contains("openid", "email", "name");
        assertThat(PROVIDERS.appleSecretVerified()).isTrue();
        assertThat(get(browser, "/register/social").body()).contains("애플", "value=\"relay123@privaterelay.appleid.com\"");

        assertThat(location(submitForm(browser, "/register/social", "/register/social",
                socialSignUp("애플회원", "relay123@privaterelay.appleid.com")))).isEqualTo("/");
        assertThat(userByEmail("relay123@privaterelay.appleid.com").getUsername()).startsWith("apple_");
        assertThat(lastAudit("MEMBER_SOCIAL_REGISTER")).containsEntry("detail",
                "username=" + userByEmail("relay123@privaterelay.appleid.com").getUsername() + ", provider=apple");
    }

    @Test
    void aMemberLinksAndUnlinksProvidersFromTheirPage() throws Exception {
        var member = memberWithPassword("linking-member");
        var browser = browser();
        loginMember(browser, "linking-member", PASSWORD);
        var page = get(browser, SOCIAL_ROW).body();
        // Every SNS of the site is in sight, each with its own password box under it.
        assertThat(page).contains("action=\"/my/social/kakao/link\"", "action=\"/my/social/google/link\"", "연동하기", "id=\"social-kakao-password\"");

        // A refused password opens the line it was typed in.
        assertThat(location(submitForm(browser, SOCIAL_ROW, "/my/social/kakao/link",
                Map.of("edit", "social", "sns", "kakao", "currentPassword", "")))).isEqualTo(SOCIAL_ROW);
        assertThat(get(browser, SOCIAL_ROW).body())
                .containsPattern("(?s)id=\"social-kakao\">\\s*<details [^>]*open(?:(?!id=\"social-google\").)*id=\"currentPassword-error\"");
        PROVIDERS.nextUser("kakao", user("3003", "kakao-of-linking@example.com", "링크"));
        var start = submitForm(browser, SOCIAL_ROW, "/my/social/kakao/link", Map.of("edit", "social", "currentPassword", PASSWORD));
        assertThat(continuesTo(start)).isEqualTo("/oauth2/authorization/kakao");
        assertThat(finishAtProvider(browser, "/oauth2/authorization/kakao")).isEqualTo("/my/profile?linked");

        // Still signed in as the same member, with the link listed.
        page = get(browser, "/my/profile?linked").body();
        assertThat(page).contains("SNS 계정을 연동했습니다.", "kak*************@example.com", "action=\"/my/social/kakao/unlink\"")
                .as("the SNS account's email is kept masked").doesNotContain("kakao-of-linking@example.com");
        assertThat(links.findByProviderAndProviderUserId("kakao", "3003").orElseThrow().getUser().getId()).isEqualTo(member.getId());
        assertThat(lastAudit("MEMBER_SOCIAL_LINK")).containsEntry("user_id", member.getId())
                .containsEntry("detail", "username=linking-member, provider=kakao");
        // Signing in with Kakao now reaches the same account.
        assertThat(signInWith(browser(), "kakao", user("3003", "kakao-of-linking@example.com", "링크"))).isEqualTo("/");

        assertThat(location(submitForm(browser, "/my/profile", "/my/social/kakao/unlink", Map.of()))).isEqualTo("/my/profile?unlinked");
        assertThat(links.findByProviderAndProviderUserId("kakao", "3003")).isEmpty();
        assertThat(lastAudit("MEMBER_SOCIAL_UNLINK")).containsEntry("detail", "username=linking-member, provider=kakao");
        assertThat(get(browser, "/my/profile?unlinked").body()).contains("SNS 연동을 해제했습니다.")
                .contains("action=\"/my/social/kakao/link\"");
    }

    @Test
    void anSnsAccountOfAnotherMemberCannotBeLinkedAndACancelledLinkLeavesTheMemberSignedIn() throws Exception {
        signUpWith(browser(), "naver", user("naver-owned", "naver.owned@example.com", "다른회원"));
        memberWithPassword("second-linker");
        var browser = browser();
        loginMember(browser, "second-linker", PASSWORD);
        confirmIdentity(browser, PASSWORD);

        PROVIDERS.nextUser("naver", user("naver-owned", "naver.owned@example.com", "다른회원"));
        submitForm(browser, "/my/profile", "/my/social/naver/link", Map.of());
        assertThat(finishAtProvider(browser, "/oauth2/authorization/naver")).isEqualTo(SOCIAL_ROW + "&socialError=taken");
        assertThat(get(browser, SOCIAL_ROW + "&socialError=taken").body()).contains("이미 다른 계정에 연동된 SNS 계정입니다.");

        PROVIDERS.nextError("google", "access_denied");
        submitForm(browser, "/my/profile", "/my/social/google/link", Map.of());
        assertThat(finishAtProvider(browser, "/oauth2/authorization/google")).isEqualTo(SOCIAL_ROW + "&socialError=failed");
        assertThat(get(browser, "/my/profile").statusCode()).isEqualTo(200);
    }

    @Test
    void aProviderThatDoesNotAnswerEndsTheSignInInsteadOfHoldingTheRequest() throws Exception {
        for (var call : new String[][] {{"kakao", "token"}, {"naver", "userinfo"}, {"google", "userinfo"}}) {
            PROVIDERS.nextUser(call[0], user("9900" + call[0].length(), null, "무응답"));
            PROVIDERS.nextHang(call[0], call[1]);
            var started = Instant.now();
            assertThat(finishAtProvider(browser(), "/oauth2/authorization/" + call[0])).as(String.join(" ", call))
                    .isEqualTo("/login?error=social");
            assertThat(Duration.between(started, Instant.now())).as(String.join(" ", call))
                    .isBetween(TIMEOUT.minusMillis(500), FakeSocialServer.HANG.minusSeconds(5));
        }
        assertThat(signInWith(browser(), "kakao", user("990099", null, "다시응답"))).as("answering again")
                .isEqualTo("/register/social");
    }

    @Test
    void anAccountWithoutAPasswordConfirmsWithItsSnsKeepsOneWayToSignInAndRenamesOnce() throws Exception {
        var browser = browser();
        assertThat(signUpWith(browser, "naver", user("naver-solo", "naver.solo@example.com", "혼자회원"))).isEqualTo("/");
        var member = userByEmail("naver.solo@example.com");
        // A row of 내 정보 asks for the confirmation first: with the linked SNS (no password, no verified email yet).
        assertThat(get(browser, "/my/profile").body()).contains("<a id=\"row-username\" href=\"" + USERNAME_ROW + "\"")
                .doesNotContain("name=\"username\"", "name=\"currentPassword\"");
        var page = get(browser, USERNAME_ROW).body();
        assertThat(page).contains("id=\"reauth\"", "id=\"reauth-naver\"", "name=\"target\" value=\"username\"")
                .doesNotContain("id=\"row-username\"", "id=\"reauth-send-code\"", "name=\"currentPassword\"");
        // Nothing changes before it.
        assertThat(location(submitForm(browser, USERNAME_ROW, "/my/social/naver/unlink", Map.of("edit", "social")))).isEqualTo(SOCIAL_ROW);
        assertThat(get(browser, SOCIAL_ROW).body()).contains("id=\"reauth-expired\"");
        assertThat(links.findByProviderAndProviderUserId("naver", "naver-solo")).isPresent();

        // Signing in again with another SNS account proves nothing; with the linked one it confirms.
        PROVIDERS.nextUser("naver", user("naver-stranger", "naver.stranger@example.com", "남"));
        var target = Map.of("target", "username");
        assertThat(continuesTo(submitForm(browser, USERNAME_ROW, "/my/reauth/sns/naver", target)))
                .isEqualTo("/oauth2/authorization/naver");
        assertThat(finishAtProvider(browser, "/oauth2/authorization/naver")).isEqualTo(USERNAME_ROW + "&reauthError=mismatch");
        assertThat(get(browser, USERNAME_ROW + "&reauthError=mismatch").body()).contains("이 계정에 연동된 SNS 계정이 아닙니다.")
                .doesNotContain("id=\"row-username\"");
        assertThat(location(submitForm(browser, USERNAME_ROW, "/my/reauth/sns/kakao", target)))
                .as("not linked").isEqualTo(USERNAME_ROW + "&reauthError=unavailable");
        PROVIDERS.nextUser("naver", user("naver-solo", "naver.solo@example.com", "혼자회원"));
        submitForm(browser, USERNAME_ROW, "/my/reauth/sns/naver", target);
        assertThat(finishAtProvider(browser, "/oauth2/authorization/naver")).as("back to the row").isEqualTo(USERNAME_ROW);
        page = get(browser, USERNAME_ROW).body();
        assertThat(page).containsPattern("<details [^>]*id=\"row-username\"[^>]*open").contains("아이디와 비밀번호로도 로그인할 수 있게 됩니다.")
                .doesNotContain("name=\"currentPassword\"", "id=\"reauth-naver\"");

        // The only way to sign in cannot be removed.
        assertThat(location(submitForm(browser, "/my/profile", "/my/social/naver/unlink", Map.of())))
                .isEqualTo(SOCIAL_ROW + "&socialError=last");
        assertThat(links.findByProviderAndProviderUserId("naver", "naver-solo")).isPresent();

        assertThat(location(submitForm(browser, "/my/profile", "/my/nickname", Map.of("nickname", "혼자회원2")))).isEqualTo("/my/profile?saved");

        // The generated username is replaced once.
        assertThat(location(submitForm(browser, "/my/profile", "/my/username", Map.of("username", "solo-member"))))
                .isEqualTo("/my/profile?saved");
        var renamed = userRepository.findById(member.getId()).orElseThrow();
        assertThat(renamed.getUsername()).isEqualTo("solo-member");
        assertThat(renamed.getUsernameGenerated()).isFalse();
        assertThat(get(browser, "/my/profile?saved").body()).contains("저장했습니다.", "id=\"my-username\"", ">solo-member<", "혼자회원2")
                .doesNotContain("id=\"row-username\"");
        assertThat(lastAudit("MEMBER_USERNAME_CHANGE")).containsEntry("user_id", member.getId());
        var again = submitForm(browser, "/my/profile", "/my/username", Map.of("username", "solo-again"));
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(userRepository.findById(member.getId()).orElseThrow().getUsername()).isEqualTo("solo-member");

        // Setting a password enables the username form login; with it, the SNS link may now go.
        assertThat(location(submitForm(browser, "/my/profile", "/my/password",
                Map.of("newPassword", PASSWORD, "newPasswordConfirm", PASSWORD)))).isEqualTo("/my/profile?saved");
        loginMember(browser(), "solo-member", PASSWORD);
        assertThat(location(submitForm(browser, "/my/profile", "/my/social/naver/unlink", Map.of())))
                .isEqualTo("/my/profile?unlinked");
    }

    @Test
    void aWithdrawnOrBlockedMemberCannotSignInThroughSns() throws Exception {
        var browser = browser();
        assertThat(signUpWith(browser, "naver", user("naver-leaving", "naver.leaving@example.com", "떠날회원"))).isEqualTo("/");
        assertThat(get(browser, "/my/withdraw").body()).contains("id=\"reauth-naver\"").doesNotContain("id=\"withdraw-confirm\"");
        assertThat(location(submitForm(browser, "/my/withdraw", "/my/withdraw", Map.of())))
                .as("not before the confirmation").isEqualTo("/my/withdraw?reauthExpired");
        PROVIDERS.nextUser("naver", user("naver-leaving", "naver.leaving@example.com", "떠날회원"));
        submitForm(browser, "/my/withdraw", "/my/reauth/sns/naver", Map.of("target", "withdraw"));
        assertThat(finishAtProvider(browser, "/oauth2/authorization/naver")).as("back to 회원 탈퇴").isEqualTo("/my/withdraw");
        var withdraw = submitForm(browser, "/my/withdraw", "/my/withdraw", Map.of());
        assertThat(location(withdraw)).isEqualTo("/login?withdrawn");
        assertThat(signInWith(browser(), "naver", user("naver-leaving", "naver.leaving@example.com", "떠날회원")))
                .isEqualTo("/login?error=social-unavailable");

        signUpWith(browser(), "kakao", user("4004", "kakao.blocked@example.com", "막힌회원"));
        var blocked = userByEmail("kakao.blocked@example.com");
        blocked.setStatus(MemberStatus.BLOCKED);
        userRepository.save(blocked);
        var page = browser();
        assertThat(signInWith(page, "kakao", user("4004", "kakao.blocked@example.com", "막힌회원")))
                .isEqualTo("/login?error=social-unavailable");
        assertThat(get(page, "/login?error=social-unavailable").body()).contains("이 SNS 계정으로는 로그인할 수 없습니다.");
    }

    @Test
    void aCancelledSignInAndMissingWaitingAccountGoBackToTheLoginPage() throws Exception {
        PROVIDERS.nextError("naver", "access_denied");
        var browser = browser();
        assertThat(finishAtProvider(browser, "/oauth2/authorization/naver")).isEqualTo("/login?error=social");
        assertThat(get(browser, "/login?error=social").body()).contains("SNS 로그인을 완료하지 못했습니다.");
        assertThat(location(get(browser(), "/register/social"))).isEqualTo("/login?error=social-expired");
        assertThat(location(get(browser(), "/login/social/link"))).isEqualTo("/login?error=social-expired");

        // Cancelling drops the waiting account.
        assertThat(signInWith(browser, "kakao", user("5005", null, "취소회원"))).isEqualTo("/register/social");
        assertThat(location(submitForm(browser, "/register/social", "/login/social/cancel", Map.of()))).startsWith("/login");
        assertThat(location(get(browser, "/register/social"))).isEqualTo("/login?error=social-expired");
    }
}
