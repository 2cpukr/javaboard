package com.javaboard.controller.admin.block;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AccessBlock;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AccessBlockRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.service.block.AccessBlocksChangedEvent;
import com.javaboard.service.block.BlockedEmailDomains;
import com.javaboard.service.block.EmailDomain;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Email domain blocks: administrators with the menu add (several at once), change and remove domains; members cannot
 * use an email of a blocked domain or its subdomains when they sign up, sign up through SNS or change their email,
 * while administrators' member management and emails kept from before stay allowed.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmailDomainBlockTest extends WebIntegrationTest {

    private static final String PASSWORD = "MailBlock!pass1";
    private static final String API = "/api/admin/email-domain-blocks";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private AccessBlockRepository blockRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private BlockedEmailDomains blockedEmailDomains;

    @Autowired
    private MemberSocialService socialService;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("mailblock-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("mailblock-plain-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
    }

    @AfterEach
    void unblock() {
        jdbcTemplate.update("DELETE FROM access_blocks");
        blockedEmailDomains.onChanged(new AccessBlocksChangedEvent());
    }

    private HttpResponse<String> api(String method, String path, String body) throws Exception {
        if (body != null) {
            return sendJson(method, path, "mailblock-admin", PASSWORD, body);
        }
        var request = request(path, "mailblock-admin", PASSWORD).method(method, HttpRequest.BodyPublishers.noBody());
        return send(withCsrf(request, "mailblock-admin", PASSWORD));
    }

    private static String block(String domains, String reason) {
        return """
                {"domains":"%s","reason":%s,"expiresOn":null}""".formatted(domains,
                reason == null ? "null" : "\"" + reason + "\"");
    }

    private void blockNow(String... domains) throws Exception {
        var created = api("POST", API, block(String.join("\\n", domains), null));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    }

    private HttpResponse<String> register(String username, String email) throws Exception {
        return submitForm(browser(), "/register", "/register", signUpFields(username, PASSWORD, username + "-nick", email));
    }

    @Test
    void domainsAreReadAsPeopleTypeThem() {
        assertThat(EmailDomain.parse(" @Test.COM ")).map(EmailDomain::name).hasValue("test.com");
        assertThat(EmailDomain.parse("*.mail.test.com.")).map(EmailDomain::name).hasValue("mail.test.com");
        assertThat(EmailDomain.parse(".xyz")).map(EmailDomain::name).hasValue("xyz");
        assertThat(EmailDomain.parse("메일.한국")).map(EmailDomain::name).hasValue("xn--h32bq4v.xn--3e0b707e");
        assertThat(EmailDomain.parse("xn--h32bq4v.xn--3e0b707e").orElseThrow().display()).isEqualTo("메일.한국");
        for (var invalid : new String[]{"", "test..com", "-test.com", "te_st.com", "a b.com", "user@test.com", "x".repeat(101)}) {
            assertThat(EmailDomain.parse(invalid)).as(invalid).isEmpty();
        }
        assertThat(EmailDomain.ofEmail("Kim@Mail.Test.com")).map(EmailDomain::name).hasValue("mail.test.com");
        assertThat(EmailDomain.ofEmail("no-at-sign")).isEmpty();
    }

    @Test
    void aBlockCoversItsSubdomainsAndATopLevelDomainCoversEveryAddressUnderIt() throws Exception {
        blockNow("test.com", "xyz");
        assertThat(blockedEmailDomains.isBlocked("kim@test.com")).isTrue();
        assertThat(blockedEmailDomains.isBlocked("kim@MAIL.test.com")).isTrue();
        assertThat(blockedEmailDomains.isBlocked("kim@anything.xyz")).isTrue();
        assertThat(blockedEmailDomains.isBlocked("kim@mytest.com")).as("not a subdomain").isFalse();
        assertThat(blockedEmailDomains.isBlocked("kim@test.com.kr")).isFalse();
        assertThat(blockedEmailDomains.isBlocked("kim@example.com")).isFalse();

        // An ended block no longer applies.
        blockRepository.save(new AccessBlock(AccessBlock.TYPE_EMAIL_DOMAIN, "old.net", null, Instant.now().minusSeconds(60)));
        blockedEmailDomains.onChanged(new AccessBlocksChangedEvent());
        assertThat(blockedEmailDomains.isBlocked("kim@old.net")).isFalse();
    }

    @Test
    void administratorsAddSeveralDomainsAtOnceAndChangeOrRemoveThem() throws Exception {
        blockNow("mailinator.com");
        var created = api("POST", API, block("@Mailinator.com\\n*.yopmail.com, 10minutemail.com\\n\\nyopmail.com", "일회용"));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var json = JsonPath.parse(created.body());
        assertThat(json.read("$.added", List.class)).containsExactly("yopmail.com", "10minutemail.com");
        assertThat(json.read("$.skipped", List.class)).containsExactly("mailinator.com");
        var yopmail = blockRepository.findByBlockTypeAndBlockValue(AccessBlock.TYPE_EMAIL_DOMAIN, "yopmail.com").orElseThrow();
        assertThat(yopmail.getReason()).isEqualTo("일회용");
        assertThat(lastAudit("EMAIL_DOMAIN_BLOCK_CREATE")).containsEntry("target_id", String.valueOf(
                blockRepository.findByBlockTypeAndBlockValue(AccessBlock.TYPE_EMAIL_DOMAIN, "10minutemail.com").orElseThrow().getId()));

        // One entry that is not a domain refuses the whole request.
        var invalid = api("POST", API, block("good.com\\nbad_domain", null));
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(invalid.body()).contains("bad_domain");
        assertThat(blockRepository.findByBlockTypeAndBlockValue(AccessBlock.TYPE_EMAIL_DOMAIN, "good.com")).isEmpty();

        var admin = browser();
        login(admin, "mailblock-admin", PASSWORD);
        var page = get(admin, "/admin/email-domain-blocks");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("yopmail.com", "10minutemail.com", "mailinator.com", "일회용", "차단 중", "계속");

        var changed = api("PUT", API + "/" + yopmail.getId(), block("guerrillamail.com", "바꿈"));
        assertThat(changed.statusCode()).as(changed.body()).isEqualTo(200);
        assertThat(JsonPath.parse(changed.body()).read("$.domain", String.class)).isEqualTo("guerrillamail.com");
        assertThat(lastAudit("EMAIL_DOMAIN_BLOCK_UPDATE")).containsEntry("target_id", String.valueOf(yopmail.getId()));
        assertThat(api("PUT", API + "/" + yopmail.getId(), block("a.com\\nb.com", null)).statusCode()).isEqualTo(400);
        assertThat(api("PUT", API + "/" + yopmail.getId(), block("mailinator.com", null)).statusCode()).isEqualTo(409);

        assertThat(api("DELETE", API + "/" + yopmail.getId(), null).statusCode()).isEqualTo(204);
        assertThat(lastAudit("EMAIL_DOMAIN_BLOCK_DELETE")).containsEntry("target_id", String.valueOf(yopmail.getId()));
        assertThat(api("DELETE", API + "/" + yopmail.getId(), null).statusCode()).isEqualTo(404);

        // An IP block id is not an email domain block.
        var ip = blockRepository.save(new AccessBlock(AccessBlock.TYPE_IP, "10.0.0.0/8", null, null));
        assertThat(api("DELETE", API + "/" + ip.getId(), null).statusCode()).isEqualTo(404);

        assertThat(sendJson("POST", API, "mailblock-plain-admin", PASSWORD, block("x.com", null)).statusCode()).isEqualTo(403);
    }

    @Test
    void membersCannotSignUpOrChangeToABlockedDomainButKeepAnEarlierEmail() throws Exception {
        assertThat(location(register("mailblock-early", "early@later-blocked.com"))).isEqualTo("/login?registered");
        blockNow("test.com", "later-blocked.com");

        for (var email : new String[]{"kim@test.com", "kim@mail.test.com"}) {
            var refused = register("mailblock-new", email);
            assertThat(refused.statusCode()).as(email).isEqualTo(200);
            assertThat(refused.body()).as(email).contains(BlockedEmailDomains.BLOCKED, "id=\"email-error\"");
        }
        assertThat(userRepository.findByUsername("mailblock-new")).isEmpty();
        assertThat(location(register("mailblock-new", "kim@example.com"))).isEqualTo("/login?registered");

        var member = browser();
        loginMember(member, "mailblock-early", PASSWORD);
        confirmIdentity(member, PASSWORD);
        var fields = new LinkedHashMap<String, String>();
        fields.put("nickname", "mailblock-early-new");
        fields.put("email", "early@later-blocked.com");
        fields.put("newPassword", "");
        fields.put("newPasswordConfirm", "");
        fields.put("currentPassword", PASSWORD);
        assertThat(location(submitForm(member, "/my/profile/edit", "/my/profile", fields))).as("kept email").isEqualTo("/my/profile/edit?updated");

        fields.put("email", "early@test.com");
        var refused = submitForm(member, "/my/profile/edit", "/my/profile", fields);
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains(BlockedEmailDomains.BLOCKED);
        assertThat(jdbcTemplate.queryForObject("SELECT email FROM user_profiles p JOIN users u ON u.id = p.user_id "
                + "WHERE u.username = ?", String.class, "mailblock-early")).isEqualTo("early@later-blocked.com");
    }

    @Test
    void administratorsMayStillGiveAMemberABlockedDomain() throws Exception {
        blockNow("test.com");
        var created = sendJson("POST", "/api/admin/members", "mailblock-admin", PASSWORD, """
                {"username":"mailblock-byadmin","password":"S3cure!pass","email":"byadmin@test.com","nickname":"도메인예외회원"}
                """);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    }

    @Test
    void snsSignUpLeavesOutAndRefusesABlockedEmail() throws Exception {
        blockNow("test.com");
        var profile = new SocialProfile("naver", "mailblock-sns-1", "sns@test.com", "메일차단SNS");
        assertThat(socialService.suggestedForm(profile).getEmail()).isNull();
        var allowed = new SocialProfile("naver", "mailblock-sns-2", "sns@example.com", "메일허용SNS");
        assertThat(socialService.suggestedForm(allowed).getEmail()).isEqualTo("sns@example.com");

        var form = socialService.suggestedForm(allowed);
        form.setEmail("typed@sub.test.com");
        form.setAgreeTerms(true);
        form.setAgreeCollection(true);
        var refused = catchThrowable(() -> socialService.register(allowed, form));
        assertThat(refused).hasMessageContaining(BlockedEmailDomains.BLOCKED);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_profiles WHERE email = ?", Long.class,
                "typed@sub.test.com")).isZero();
    }
}
