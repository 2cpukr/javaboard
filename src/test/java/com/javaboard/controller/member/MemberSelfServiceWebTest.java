package com.javaboard.controller.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.security.LoginLimitSettings;
import com.javaboard.security.ReauthRequiredInterceptor;
import com.javaboard.security.SignupLimit;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.MemberAccountRules;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.member.NicknameChangeLimit;
import com.javaboard.service.member.SignupGroups;
import com.javaboard.support.InParallel;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sign-up, the member's own page and withdrawal over HTTP, with the browser-like client: pages, CSRF, sessions,
 * audit rows and the sign-in block after withdrawal. Usernames start with "self-" (contexts are shared).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MemberSelfServiceWebTest extends WebIntegrationTest {

    private static final String PASSWORD = "Member!pass1";
    private static final String NEW_PASSWORD = "Changed!pass2";
    private static final String SAVED = "/my/profile?saved";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserGroupRepository groupRepository;

    @Autowired
    private UserGroupMemberRepository membershipRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static Map<String, String> signUp(String username) {
        return signUpFields(username, PASSWORD, username + "-nick", username + "@example.com");
    }

    private HttpResponse<String> register(HttpClient client, Map<String, String> fields) throws Exception {
        return submitForm(client, "/register", "/register", fields);
    }

    private User registered(String username) throws Exception {
        assertThat(location(register(browser(), signUp(username)))).isEqualTo("/login?registered");
        return userRepository.findByUsername(username).orElseThrow();
    }

    private HttpClient signedIn(String username, String password) throws Exception {
        var client = browser();
        loginMember(client, username, password);
        confirmIdentity(client, password);
        return client;
    }

    @Test
    void theSignUpPageIsOpenAndBuiltForSmallScreens() throws Exception {
        var page = get(browser(), "/register");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">",
                "max-w-md", "w-full", "mx-auto", "px-4", "sm:px-6", "py-3", "text-base", "/site-ui/site-");
        var login = get(browser(), "/login");
        assertThat(login.body()).contains("href=\"/register\"");
    }

    /** The input tag of a field, and the label that comes before it. */
    private static String labelAndInput(String html, String id) {
        var matcher = java.util.regex.Pattern.compile("<label for=\"" + id + "\".*?<input[^>]*id=\"" + id + "\"[^>]*>",
                java.util.regex.Pattern.DOTALL).matcher(html);
        assertThat(matcher.find()).as(id).isTrue();
        return matcher.group();
    }

    @Test
    void requiredFieldsAreMarkedWithARedStarAndForScreenReaders() throws Exception {
        var register = get(browser(), "/register").body();
        assertThat(register).contains("표시는 필수 입력 항목입니다.");
        for (var id : List.of("username", "password", "passwordConfirm", "nickname", "email")) {
            assertThat(labelAndInput(register, id)).contains("class=\"required-mark", "(필수)", "aria-required=\"true\"");
        }
        // Hints sit right under their input and are read out with it.
        assertThat(labelAndInput(register, "username")).contains("aria-describedby=\"username-hint\"");
        assertThat(register).contains("id=\"username-hint\"");

        registered("self-required");
        var client = browser();
        loginMember(client, "self-required", PASSWORD);
        // The rows of 내 정보 say it to screen readers too; every box there is required (my-page.css hides the stars).
        var rows = get(client, "/my/profile").body();
        for (var id : List.of("nickname", "email", "newPassword", "newPasswordConfirm", "email-password", "password-password")) {
            assertThat(labelAndInput(rows, id)).as(id).contains("aria-required=\"true\"");
        }
    }

    @Test
    void signingUpCreatesAnActiveMemberWithAnEncodedPasswordAndAnAudit() throws Exception {
        var user = registered("self-signup");

        assertThat(user.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(user.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).isTrue();
        var profile = jdbcTemplate.queryForMap("SELECT nickname, email FROM user_profiles WHERE user_id = ?", user.getId());
        assertThat(profile).containsEntry("NICKNAME", "self-signup-nick").containsEntry("EMAIL", "self-signup@example.com");
        // No INDIVIDUAL group has been created by an administrator in this context: no membership.
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_group_members WHERE user_id = ?",
                Integer.class, user.getId())).isZero();

        var audit = lastAudit("MEMBER_REGISTER");
        assertThat(audit).containsEntry("USER_ID", user.getId()).containsEntry("IP_ADDRESS", "127.0.0.1");
        assertThat(String.valueOf(audit.get("DETAIL"))).isEqualTo("username=self-signup").doesNotContain(PASSWORD);
    }

    @Test
    void signingUpNeedsBothAgreementsAndRecordsWhenTheyWereGiven() throws Exception {
        var page = get(browser(), "/register").body();
        assertThat(page).contains("약관 동의", "id=\"agreeAll\"", "id=\"agreeTerms\"", "id=\"agreeCollection\"",
                "href=\"/legal/terms\"", "href=\"/legal/collection\"", "href=\"/legal/privacy\"", "/site-ui/consent-",
                // "보기" opens each document in a popup on the page rather than in a new window.
                "data-policy-dialog=\"policy-dialog-terms\"", "<dialog id=\"policy-dialog-terms\"",
                "data-policy-dialog=\"policy-dialog-privacy\"", "<dialog id=\"policy-dialog-privacy\"")
                .doesNotContain("target=\"_blank\"");
        // "전체 동의" only helps on the page; it is not a form field.
        assertThat(page).doesNotContain("name=\"agreeAll\"");

        var withoutAgreements = signUp("self-no-consent");
        withoutAgreements.remove("agreeTerms");
        withoutAgreements.remove("agreeCollection");
        var refused = register(browser(), withoutAgreements);
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("이용약관에 동의해 주세요.", "개인정보 수집·이용에 동의해 주세요.",
                "aria-describedby=\"agreeTerms-error\"", "id=\"agreeCollection-error\"");
        var onlyTerms = signUp("self-no-consent");
        onlyTerms.remove("agreeCollection");
        assertThat(register(browser(), onlyTerms).body()).contains("개인정보 수집·이용에 동의해 주세요.")
                .doesNotContain("이용약관에 동의해 주세요.");
        assertThat(userRepository.findByUsername("self-no-consent")).isEmpty();

        var before = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        var user = registered("self-consent");
        assertThat(user.getTermsAgreedAt()).isAfterOrEqualTo(before);
        // The collection agreement is a user_consents row.
        assertThat(jdbcTemplate.queryForObject("SELECT agreed FROM user_consents WHERE user_id = ? AND consent_type = ?",
                Boolean.class, user.getId(), "collection")).isTrue();
    }

    @Test
    void newMembersJoinTheIndividualGroupOnlyWhenAnAdministratorCreatedItAndItIsActive() throws Exception {
        var group = groupRepository.findAll().stream()
                .filter(candidate -> SignupGroups.CODE.equals(candidate.getCode())).findFirst()
                .orElseGet(() -> groupRepository.save(new UserGroup(SignupGroups.CODE, "개인", null)));
        try {
            var joined = registered("self-group-on");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_group_members WHERE user_id = ? AND group_id = ?",
                    Integer.class, joined.getId(), group.getId())).isEqualTo(1);

            group.setIsActive(false);
            groupRepository.save(group);
            var notJoined = registered("self-group-off");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_group_members WHERE user_id = ?",
                    Integer.class, notJoined.getId())).isZero();
        } finally {
            jdbcTemplate.update("DELETE FROM user_group_members WHERE group_id = ?", group.getId());
            groupRepository.delete(group);
        }
    }

    @Test
    void invalidOrTakenInputComesBackOnTheFormWithoutCreatingAnAccount() throws Exception {
        registered("self-taken");

        var invalid = signUp("Bad Name!");
        invalid.put("password", "short");
        invalid.put("passwordConfirm", "different");
        invalid.put("email", "not-an-email");
        var response = register(browser(), invalid);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("아이디는 영문 소문자", "비밀번호는 공백 없이", "올바른 이메일 형식이 아닙니다.",
                "aria-invalid=\"true\"").doesNotContain("value=\"short\"");

        var mismatch = signUp("self-mismatch");
        mismatch.put("passwordConfirm", "Other!pass9");
        assertThat(register(browser(), mismatch).body()).contains("비밀번호 확인이 일치하지 않습니다.");

        var sameUsername = signUp("self-taken");
        sameUsername.put("email", "other-address@example.com");
        sameUsername.put("nickname", "other-nick");
        // A taken username or email is refused without saying which (the field errors would tell an account exists).
        assertThat(register(browser(), sameUsername).body()).contains(AccountService.SIGNUP_TAKEN)
                .doesNotContain("이미 사용 중인 아이디입니다.", "id=\"username-error\"");

        var sameEmail = signUp("self-other");
        sameEmail.put("email", "SELF-TAKEN@example.com ");
        assertThat(register(browser(), sameEmail).body()).contains(AccountService.SIGNUP_TAKEN)
                .doesNotContain("이미 사용 중인 이메일입니다.", "id=\"email-error\"");

        assertThat(userRepository.findByUsername("self-mismatch")).isEmpty();
        assertThat(userRepository.findByUsername("self-other")).isEmpty();
    }

    /** A nickname is shown on posts, so one that reads like the username would tell it; an old one stays as it is. */
    @Test
    void aNicknameLikeTheUsernameIsRefusedAtSignUpAndWhenChanged() throws Exception {
        for (var nickname : List.of("self-same", "Self-Same", "self - same")) {
            var form = signUp("self-same");
            form.put("nickname", nickname);
            assertThat(register(browser(), form).body()).as(nickname).contains(MemberAccountRules.NICKNAME_IS_USERNAME);
        }
        assertThat(userRepository.findByUsername("self-same")).isEmpty();

        var user = registered("self-same");
        var client = signedIn("self-same", PASSWORD);
        assertThat(submitForm(client, "/my/profile", "/my/nickname", Map.of("nickname", "Self-Same")).body())
                .contains(MemberAccountRules.NICKNAME_IS_USERNAME);

        // One who has had it since before the rule changes other things without being asked for a new nickname.
        jdbcTemplate.update("UPDATE user_profiles SET nickname = 'self-same', nickname_key = 'self-same' WHERE user_id = ?",
                user.getId());
        assertThat(location(submitForm(client, "/my/profile", "/my/email", Map.of("email", "self-same2@example.com"))))
                .isEqualTo(SAVED);
    }

    @Test
    void theSameSignUpSentInParallelMakesOneAccountAndRefusesTheRestOnTheForm() throws Exception {
        int accounts = 0;
        for (var answer : InParallel.run(8, n -> register(browser(), signUp("self-rush")))) {
            if (answer.statusCode() == 302) {
                accounts++;
            } else {
                // Never the JSON constraint error: the form again, with the usual refusal.
                // Whichever check meets the winner's account (the first check, the account checks after
                // the winner committed between them, or the unique key), the refusal never says whether the
                // username or the email is the one taken; the same nickname may be named, as on any sign-up.
                assertThat(answer.statusCode()).isEqualTo(200);
                assertThat(answer.body()).containsAnyOf(AccountService.SIGNUP_TAKEN, AccountService.NICKNAME_TAKEN)
                        .doesNotContain(AccountService.USERNAME_TAKEN, AccountService.EMAIL_TAKEN);
            }
        }
        assertThat(accounts).isEqualTo(1);
        assertThat(userRepository.findByUsername("self-rush")).isPresent();
    }

    @Test
    void membersReachTheirOwnPageButNeverTheAdminArea() throws Exception {
        registered("self-landing");
        var client = signedIn("self-landing", PASSWORD);

        var home = get(client, "/my");
        assertThat(home.statusCode()).isEqualTo(200);
        assertThat(home.body()).contains("id=\"my-articles\"", "id=\"my-comments\"", "id=\"my-scraps\"", "id=\"my-info\"",
                        "self-landing-nick", "아이디 self-landing<", "id=\"my-account-link\"")
                .as("마이페이지 shows who it is, no form and no email").doesNotContain("value=\"self-landing-nick\"",
                        "self-landing@example.com", "edit=email", "edit=password");
        var info = get(client, "/my/profile");
        assertThat(info.statusCode()).isEqualTo(200);
        assertThat(info.body()).contains(">self-landing<", "id=\"my-joined\"", "value=\"self-landing-nick\"",
                "value=\"self-landing@example.com\"", "id=\"withdraw-link\"");
        assertThat(location(get(client, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
    }

    /** The member's groups stand beside the level on 마이페이지 and under it on 내 정보, which says each thing once and in its box. */
    @Test
    void theGroupsAreShownWithTheLevel() throws Exception {
        registered("self-group");
        assertThat(get(signedIn("self-group", PASSWORD), "/my/profile").body()).doesNotContain("id=\"my-groups\"");
        membershipRepository.save(new UserGroupMember(userRepository.findByUsername("self-group").orElseThrow(),
                groupRepository.save(new UserGroup("SELF_SHOWN", "보이는그룹", null))));
        var client = signedIn("self-group", PASSWORD);
        assertThat(get(client, "/my").body()).satisfies(inOrder("class=\"my-who-name\">self-group-nick<", ">Lv ",
                "class=\"my-who-group\">보이는그룹<", ">아이디 self-group<", ">가입일 ", "class=\"my-face\""));
        assertThat(get(client, "/my/profile").body()).satisfies(inOrder(">프로필</h2>", "id=\"row-nickname\"", "id=\"my-level\"", ">Lv ",
                "id=\"my-groups\"", ">보이는그룹<", ">계정</h2>", "id=\"my-username\"", ">self-group<", "id=\"row-email\"",
                "id=\"row-password\"", "id=\"my-joined\"", "id=\"my-sign-ins-link\"", "id=\"withdraw-link\""));
    }

    /** 내 정보 opens its rows without a question; the first change carries the password, the ones after it do not. */
    @Test
    void thePasswordIsAskedOnceAndNextToTheFirstChange() throws Exception {
        registered("self-gate");
        var client = browser();
        loginMember(client, "self-gate", PASSWORD);
        assertThat(get(client, "/my/profile?edit=email").body())
                .containsPattern("<details [^>]*id=\"row-email\"[^>]*open")
                .contains("id=\"email-password\"", "id=\"password-password\"")
                .doesNotContain("id=\"nickname-password\"", "id=\"currentPassword-error\"");

        // Without it, or with a wrong one, nothing changes: the row opens again with what was typed and the reason.
        var typed = new LinkedHashMap<String, String>(Map.of("edit", "email", "email", "self-gate-new@example.com", "currentPassword", ""));
        for (var refused : List.of(Map.entry("", MemberSelfService.PASSWORD_REQUIRED),
                Map.entry("Wrong!pass3", MemberSelfService.WRONG_PASSWORD))) {
            typed.put("currentPassword", refused.getKey());
            assertThat(location(submitForm(client, "/my/profile", "/my/email", typed))).isEqualTo("/my/profile?edit=email");
            var row = get(client, "/my/profile?edit=email").body();
            assertThat(row).contains("id=\"currentPassword-error\"", refused.getValue(), "value=\"self-gate-new@example.com\"")
                    .doesNotContain("Wrong!pass3");
            assertThat(emailOf("self-gate")).isEqualTo("self-gate@example.com");
            // The next look shows what is stored again.
            assertThat(get(client, "/my/profile?edit=email").body()).contains("value=\"self-gate@example.com\"")
                    .doesNotContain("id=\"currentPassword-error\"", "self-gate-new");
        }
        typed.put("currentPassword", PASSWORD);
        assertThat(location(submitForm(client, "/my/profile", "/my/email", typed))).isEqualTo(SAVED);
        assertThat(get(client, SAVED).body()).contains("저장했습니다.", "value=\"self-gate-new@example.com\"")
                .doesNotContain("name=\"currentPassword\"");
        assertThat(location(submitForm(client, "/my/profile", "/my/email", Map.of("email", "self-gate2@example.com"))))
                .isEqualTo(SAVED);

        // Another browser signed in as the member confirms for itself.
        var other = browser();
        loginMember(other, "self-gate", PASSWORD);
        assertThat(location(submitForm(other, "/my/profile", "/my/email",
                Map.of("edit", "email", "email", "self-gate3@example.com", "currentPassword", "")))).isEqualTo("/my/profile?edit=email");
        assertThat(emailOf("self-gate")).isEqualTo("self-gate2@example.com");
    }

    /** A form opened while the confirmation lasted has no box for the password; it says so instead of losing the text. */
    @Test
    void aChangeSentAfterTheConfirmationRanOutIsNotSavedAndKeepsWhatWasTyped() throws Exception {
        registered("self-late");
        var client = browser();
        loginMember(client, "self-late", PASSWORD);
        assertThat(location(submitForm(client, "/my/profile", "/my/email",
                Map.of("edit", "email", "email", "self-late-new@example.com"))))
                .isEqualTo("/my/profile?edit=email");
        assertThat(get(client, "/my/profile?edit=email").body()).contains(ReauthRequiredInterceptor.EXPIRED,
                "value=\"self-late-new@example.com\"", "id=\"email-password\"");
        assertThat(emailOf("self-late")).isEqualTo("self-late@example.com");
    }

    /** What others read of the member, not what signs in: no password, and none is asked for because of it. */
    @Test
    void theNicknameIsSavedWithoutThePassword() throws Exception {
        registered("self-freenick");
        var client = browser();
        loginMember(client, "self-freenick", PASSWORD);
        assertThat(location(changeNickname(client, "self-freenick-new"))).isEqualTo(SAVED);
        assertThat(nicknameOf("self-freenick")).isEqualTo("self-freenick-new");
        // It confirms nothing: the email still asks.
        assertThat(get(client, "/my/profile").body()).contains("id=\"email-password\"");
        assertThat(location(submitForm(client, "/my/profile", "/my/email",
                Map.of("edit", "email", "email", "self-freenick2@example.com")))).isEqualTo("/my/profile?edit=email");
        assertThat(emailOf("self-freenick")).isEqualTo("self-freenick@example.com");
    }

    private String emailOf(String username) {
        return profileValue("email", username);
    }

    private String nicknameOf(String username) {
        return profileValue("nickname", username);
    }

    private String profileValue(String column, String username) {
        return jdbcTemplate.queryForObject("SELECT p." + column + " FROM user_profiles p JOIN users u ON u.id = p.user_id "
                + "WHERE u.username = ?", String.class, username);
    }

    @Test
    void theMemberPageNeedsASignedInMemberNotAnAdministrator() throws Exception {
        for (var path : List.of("/my", "/my/profile")) {
            assertThat(location(get(browser(), path))).as(path).startsWith("/login");
        }

        var user = new User("self-admin", passwordEncoder.encode(PASSWORD));
        adminUserRepository.save(new AdminUser(userRepository.save(user), AdminRole.ADMIN));
        var admin = browser();
        login(admin, "self-admin", PASSWORD);
        for (var path : List.of("/my", "/my/profile")) {
            assertThat(get(admin, path).statusCode()).as(path).isEqualTo(403);
        }
    }

    @Test
    void eachRowSavesItsOwnValueAndIsAudited() throws Exception {
        var user = registered("self-profile");
        var client = browser();
        loginMember(client, "self-profile", PASSWORD);

        // A wrong password here counts like a failed sign-in (same limits) and is in the security log.
        submitForm(client, "/my/profile", "/my/email",
                Map.of("email", "self-profile-new@example.com", "currentPassword", "Wrong!pass3"));
        assertThat(lastAudit("LOGIN_FAILURE")).containsEntry("USER_ID", user.getId()).containsEntry("PATH", "/my/profile");
        assertThat(get(client, "/my/sign-ins").body()).contains("본인 확인", "실패, 비밀번호가 틀림");

        assertThat(location(submitForm(client, "/my/profile", "/my/nickname", Map.of("nickname", "self-profile-new")))).isEqualTo(SAVED);
        var profile = jdbcTemplate.queryForMap("SELECT nickname, email, nickname_changed_at FROM user_profiles WHERE user_id = ?",
                user.getId());
        assertThat(profile).containsEntry("NICKNAME", "self-profile-new").containsEntry("EMAIL", "self-profile@example.com");
        assertThat(profile.get("NICKNAME_CHANGED_AT")).isNotNull();
        assertThat(lastAudit("MEMBER_UPDATE")).containsEntry("USER_ID", user.getId()).containsEntry("IP_ADDRESS", "127.0.0.1");

        // A refused value stays in its row, which is the only one open.
        var refused = submitForm(client, "/my/profile", "/my/email",
                Map.of("edit", "email", "email", "not-an-email", "currentPassword", PASSWORD));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("올바른 이메일 형식이 아닙니다.", "value=\"not-an-email\"", "value=\"self-profile-new\"")
                .containsPattern("<details [^>]*id=\"row-email\"[^>]*open")
                .doesNotContainPattern("<details [^>]*id=\"row-nickname\"[^>]*open");
        assertThat(location(submitForm(client, "/my/profile", "/my/email", Map.of("email", "self-profile-new@example.com"))))
                .isEqualTo(SAVED);
        assertThat(jdbcTemplate.queryForMap("SELECT nickname, email FROM user_profiles WHERE user_id = ?", user.getId()))
                .containsEntry("NICKNAME", "self-profile-new").containsEntry("EMAIL", "self-profile-new@example.com");
    }

    @Autowired
    private LoginAttemptLimiter loginLimiter;

    /** An administrator made on the server has no email, and is a member once dismissed. */
    @Test
    void aMemberWithoutAnEmailChangesTheNicknameOnTheWebAndInTheApp() throws Exception {
        var id = members().member("self-no-email", PASSWORD, "메일없는나").getId();
        var client = browser();
        loginMember(client, "self-no-email", PASSWORD);
        assertThat(location(submitForm(client, "/my/profile", "/my/nickname", Map.of("nickname", "메일없는나2")))).isEqualTo(SAVED);
        assertThat(jdbcTemplate.queryForObject("SELECT email FROM user_profiles WHERE user_id = ?", String.class, id)).isNull();

        var inApp = appCall("PUT", "/api/v1/me/profile", appToken("self-no-email", PASSWORD),
                "{\"nickname\":\"메일없는나2\",\"email\":\"\",\"currentPassword\":\"" + PASSWORD + "\"}");
        assertThat(inApp.statusCode()).as(inApp.body()).isEqualTo(200);
    }

    @Test
    void wrongCurrentPasswordsAreLimitedLikeSignIns() throws Exception {
        registered("self-guess");
        var client = browser();
        loginMember(client, "self-guess", PASSWORD);
        var fields = new LinkedHashMap<String, String>(Map.of("edit", "email", "email", "self-guess-new@example.com"));
        var limit = jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class,
                LoginLimitSettings.PER_ACCOUNT_AND_IP_KEY);
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '2' WHERE setting_key = ?", LoginLimitSettings.PER_ACCOUNT_AND_IP_KEY);
        try {
            for (var guess : List.of("Guess!pass1", "Guess!pass2")) {
                fields.put("currentPassword", guess);
                submitForm(client, "/my/profile", "/my/email", fields);
                assertThat(get(client, "/my/profile?edit=email").body()).contains(MemberSelfService.WRONG_PASSWORD);
            }
            // Even the right password is refused for a while, as on the login page.
            fields.put("currentPassword", PASSWORD);
            submitForm(client, "/my/profile", "/my/email", fields);
            assertThat(get(client, "/my/profile?edit=email").body()).contains("id=\"currentPassword-error\"", "로그인")
                    .doesNotContain(MemberSelfService.WRONG_PASSWORD);
            assertThat(emailOf("self-guess")).isEqualTo("self-guess@example.com");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", limit, LoginLimitSettings.PER_ACCOUNT_AND_IP_KEY);
            loginLimiter.clear();
        }
    }

    @Test
    void aNewNicknameWaitsTheSetPeriodSinceTheLastChange() throws Exception {
        var user = registered("self-nickwait");
        var client = signedIn("self-nickwait", PASSWORD);
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '30일' WHERE setting_key = ?", NicknameChangeLimit.KEY);
        try {
            // The first change after signing up is free; the next waits 30 days from it.
            assertThat(location(changeNickname(client, "self-nickwait-a"))).isEqualTo(SAVED);
            var refused = changeNickname(client, "self-nickwait-b");
            assertThat(refused.statusCode()).isEqualTo(200);
            assertThat(refused.body()).contains("id=\"nickname-error\"", "닉네임은 바꾼 뒤 30일이 지나야 다시 바꿀 수 있습니다.",
                    "value=\"self-nickwait-b\"");
            // The page says from when the nickname may be changed again.
            assertThat(get(client, "/my/profile").body())
                    .containsPattern("id=\"nickname-hint\"[^>]*>[^<]*[0-9-]+ [0-9]+:[0-9]+부터 바꿀 수 있습니다.");

            jdbcTemplate.update("UPDATE user_profiles SET nickname_changed_at = ? WHERE user_id = ?",
                    java.sql.Timestamp.from(Instant.now().minus(31, ChronoUnit.DAYS)), user.getId());
            assertThat(get(client, "/my/profile").body()).doesNotContain("부터 바꿀 수 있습니다.");
            assertThat(location(changeNickname(client, "self-nickwait-b"))).isEqualTo(SAVED);
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '7일' WHERE setting_key = ?", NicknameChangeLimit.KEY);
        }
        assertThat(nicknameOf("self-nickwait")).isEqualTo("self-nickwait-b");
    }

    private HttpResponse<String> changeNickname(HttpClient client, String nickname) throws Exception {
        return submitForm(client, "/my/profile", "/my/nickname", Map.of("edit", "nickname", "nickname", nickname));
    }

    @Test
    void signUpSubmissionsAreLimitedPerAddress() throws Exception {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '1분 2' WHERE setting_key = ?", SignupLimit.KEY);
        try {
            // Invalid submissions count too; the third within the minute is refused even when it is valid.
            var invalid = signUp("self-limit-a");
            invalid.put("email", "not-an-email");
            assertThat(register(browser(), invalid).body()).contains("올바른 이메일 형식이 아닙니다.");
            registered("self-limit-b");
            var refused = register(browser(), signUp("self-limit-c"));
            assertThat(refused.statusCode()).isEqualTo(200);
            assertThat(refused.body()).contains(SignupLimit.TOO_MANY, "value=\"self-limit-c\"");
            assertThat(userRepository.findByUsername("self-limit-c")).isEmpty();
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '' WHERE setting_key = ?", SignupLimit.KEY);
        }
        registered("self-limit-c");
    }

    @Test
    void changingThePasswordKeepsThisSessionAndEndsTheOthers() throws Exception {
        registered("self-password");
        var editor = signedIn("self-password", PASSWORD);
        var other = signedIn("self-password", PASSWORD);

        for (var refused : Map.of("short", "비밀번호는 공백 없이", "", "비밀번호").entrySet()) {
            assertThat(changePassword(editor, refused.getKey(), refused.getKey()).body()).contains("id=\"newPassword-error\"", refused.getValue());
        }
        assertThat(location(changePassword(editor, NEW_PASSWORD, NEW_PASSWORD))).isEqualTo(SAVED);

        assertThat(get(editor, "/my/profile").statusCode()).isEqualTo(200);
        assertThat(location(get(other, "/my/profile"))).startsWith("/login");
        assertThat(loginRedirect(browser(), "self-password", PASSWORD)).isEqualTo("/login?error=true");
        assertThat(loginRedirect(browser(), "self-password", NEW_PASSWORD)).isEqualTo("/");

        assertThat(changePassword(editor, NEW_PASSWORD, "Other!pass9").body()).contains("비밀번호 확인이 일치하지 않습니다.")
                .doesNotContain("Other!pass9", NEW_PASSWORD);
    }

    private HttpResponse<String> changePassword(HttpClient client, String password, String again) throws Exception {
        return submitForm(client, "/my/profile", "/my/password", Map.of("edit", "password", "newPassword", password, "newPasswordConfirm", again));
    }

    @Test
    void withdrawingNeedsThePasswordThenSignsOutAndBlocksSignInAndSignUp() throws Exception {
        var user = registered("self-withdraw");
        // The page asks for the password itself, also of a member who confirmed with a change of 내 정보 before.
        var client = signedIn("self-withdraw", PASSWORD);
        var otherSession = browser();
        loginMember(otherSession, "self-withdraw", PASSWORD);
        assertThat(get(otherSession, "/my/withdraw").body()).contains("id=\"withdraw-confirm\"", "autocomplete=\"current-password\"");

        assertThat(submitForm(client, "/my/withdraw", "/my/withdraw", Map.of("password", "")).body())
                .contains(MemberSelfService.PASSWORD_REQUIRED);
        var refused = submitForm(client, "/my/withdraw", "/my/withdraw", Map.of("password", "Wrong!pass3"));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains(MemberSelfService.WRONG_PASSWORD, "id=\"withdraw-confirm\"");
        assertThat(userRepository.findById(user.getId()).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);

        var sessionsBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = 'self-withdraw'", Integer.class);
        assertThat(location(submitForm(client, "/my/withdraw", "/my/withdraw", Map.of("password", PASSWORD))))
                .isEqualTo("/login?withdrawn");
        assertThat(get(browser(), "/login?withdrawn").body()).contains("회원 탈퇴가 처리되었습니다.");

        var withdrawn = userRepository.findById(user.getId()).orElseThrow();
        assertThat(withdrawn.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(withdrawn.getWithdrawnAt()).isNotNull();
        assertThat(lastAudit("MEMBER_WITHDRAW")).containsEntry("USER_ID", user.getId()).containsEntry("IP_ADDRESS", "127.0.0.1");
        // This session's row is gone; the other session ends on its next request.
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = 'self-withdraw'",
                Integer.class)).isEqualTo(sessionsBefore - 1);
        assertThat(location(get(client, "/my/profile"))).startsWith("/login");
        assertThat(location(get(otherSession, "/my/profile"))).startsWith("/login");

        assertThat(loginRedirect(browser(), "self-withdraw", PASSWORD)).isEqualTo("/login?error=true");
        var again = signUp("self-withdraw");
        assertThat(register(browser(), again).body()).contains(AccountService.SIGNUP_TAKEN);
        var sameEmail = signUp("self-withdraw-2");
        sameEmail.put("email", "self-withdraw@example.com");
        assertThat(register(browser(), sameEmail).body()).contains(AccountService.SIGNUP_TAKEN);
    }

    @Test
    void administratorsSeeTheWithdrawnMemberInTheWithdrawnListNotTheMemberList() throws Exception {
        registered("self-listed");
        var member = signedIn("self-listed", PASSWORD);
        assertThat(location(submitForm(member, "/my/withdraw", "/my/withdraw", Map.of("password", PASSWORD))))
                .isEqualTo("/login?withdrawn");

        if (userRepository.findByUsername("self-list-admin").isEmpty()) {
            var user = new User("self-list-admin", passwordEncoder.encode(PASSWORD));
            grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(user), AdminRole.ADMIN)));
        }
        var admin = browser();
        login(admin, "self-list-admin", PASSWORD);
        // The lists show members masked: the row is the member's id.
        var row = "data-id=\"" + userRepository.findByUsername("self-listed").orElseThrow().getId() + "\"";
        assertThat(get(admin, "/admin/members").body()).doesNotContain(row);
        assertThat(get(admin, "/admin/withdrawn-members").body()).contains(row);
    }
}
