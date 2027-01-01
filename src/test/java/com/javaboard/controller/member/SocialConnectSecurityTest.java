package com.javaboard.controller.member;

import com.jayway.jsonpath.JsonPath;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserOAuthAccount;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.member.SocialDisconnectService;
import com.javaboard.service.member.connect.SocialConnectMails;
import com.javaboard.service.member.connect.SocialConnectService;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.SocialWebTest;
import com.javaboard.support.WithRecordedMail;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 연결 메일: a member whose SNS account is gone connects another one through a link an administrator mails to their new
 * address. Whoever has the link gets the account, so: once, only the newest, not after it was taken back, never for an
 * account that is blocked or an administrator's, and never to somebody who only signs in from the same browser.
 * Usernames and SNS ids start with "scm-".
 */
@WithRecordedMail
class SocialConnectSecurityTest extends SocialWebTest {

    private static final String BOSS = "scm-boss";
    private static final String PASSWORD = "Member!pass1";

    @Autowired
    private UserRepository users;

    @Autowired
    private UserProfileRepository profiles;

    @Autowired
    private UserOAuthAccountRepository links;

    @Autowired
    private SocialDisconnectService disconnects;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void clean() {
        RecordingMail.clear();
        if (users.findByUsername(BOSS).isEmpty()) {
            menuAdmin(BOSS, PASSWORD);
        }
    }

    /** A member without a password who signed up with Naver, whose id there and mailbox are gone. */
    private Long member(String name) {
        return transactionTemplate.execute(status -> {
            var user = users.save(User.withGeneratedUsername(name));
            var profile = new UserProfile(user, name + "닉");
            profile.setEmail(name + "-old@example.test");
            profile.setEmailVerified(true);
            entityManager.persist(profile);
            links.save(new UserOAuthAccount(user, "naver", name + "-old", null));
            return user.getId();
        });
    }

    private String page(HttpClient browser, String path) throws Exception {
        return get(browser, path).body();
    }

    private HttpResponse<String> send(Long id, String email) throws Exception {
        return send(id, "naver", email);
    }

    private HttpResponse<String> send(Long id, String provider, String email) throws Exception {
        return sendJson("POST", "/api/admin/members/" + id + "/social/" + provider + "/mail", BOSS, PASSWORD, "{\"email\":\"" + email + "\"}");
    }

    /** The path and query of the link in the one mail to the address. */
    private String linkSent(Long id, String email) throws Exception {
        return linkSent(id, "naver", email);
    }

    private String linkSent(Long id, String provider, String email) throws Exception {
        RecordingMail.clear();
        var answer = send(id, provider, email);
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        var link = RecordingMail.link(RecordingMail.to(email));
        return link.substring(link.indexOf(SocialConnectMails.PATH));
    }

    private HttpResponse<String> press(HttpClient browser, String path) throws Exception {
        var token = path.contains("token=") ? path.substring(path.indexOf("token=") + 6) : "";
        return submitForm(browser, path, SocialConnectMails.PATH, Map.of("token", token));
    }

    /** Opens the link, presses the SNS and signs in there; where the site sends the browser. */
    private String connect(HttpClient browser, String path, String provider, String snsId) throws Exception {
        PROVIDERS.nextUser(provider, new FakeSocialServer.User(snsId, snsId + "@sns.example", "새"));
        return finishAtProvider(browser, continuesTo(press(browser, path)));
    }

    private boolean linked(String provider, String snsId, Long id) {
        return links.findUserId(provider, snsId).filter(id::equals).isPresent();
    }

    @Test
    void aMemberWhoLostTheirSnsConnectsAnotherOneAndIsSignedIn() throws Exception {
        var id = member("scm-back");
        var path = linkSent(id, "scm-back-new@example.test");
        var opened = page(browser(), path);
        assertThat(opened).contains("scm-back닉").contains("네이버로 연결").doesNotContain("scm-back-old@");
        assertThat(page(browser(), path)).as("a mail program opened it before").contains("네이버로 연결");
        assertThat(linked("naver", "scm-back-old", id)).as("opening changes nothing").isTrue();

        var browser = browser();
        assertThat(connect(browser, path, "naver", "scm-back-new")).isEqualTo("/my/profile?linked");
        assertThat(page(browser, "/my/profile")).contains("scm-back닉");
        assertThat(linked("naver", "scm-back-new", id)).isTrue();
        assertThat(links.findUserId("naver", "scm-back-old")).isEmpty();
        var profile = profiles.findById(id).orElseThrow();
        assertThat(profile.getEmail()).isEqualTo("scm-back-new@example.test");
        assertThat(profile.getEmailVerified()).isTrue();
        assertThat(RecordingMail.to("scm-back-old@example.test").getSubject()).as("the old address is told").contains("이메일 주소가 변경");

        assertThat(page(browser(), path)).as("once").contains(SocialConnectService.LINK_INVALID);
        disconnects.disconnected("naver", "scm-back-old", Instant.now());
        assertThat(linked("naver", "scm-back-new", id)).as("the old account's late notice").isTrue();
        assertThat(signInWith(browser(), "naver", new FakeSocialServer.User("scm-back-new", null, "새"))).isEqualTo("/");
        var audits = jdbcTemplate.queryForList("SELECT action FROM admin_audit_logs WHERE target_id = ?", String.class, id.toString());
        assertThat(audits).contains("MEMBER_SOCIAL_MAIL_SEND");
    }

    @Test
    void onlyTheSnsTheMailWasSentForIsReplaced() throws Exception {
        var id = member("scm-other");
        var path = linkSent(id, "kakao", "scm-other-old@example.test");
        assertThat(RecordingMail.to("scm-other-old@example.test").getSubject()).contains("SNS 연결");
        assertThat(page(browser(), path)).contains("카카오로 연결").doesNotContain("네이버로 연결");
        assertThat(connect(browser(), path, "kakao", "88001")).as("one they never had").isEqualTo("/my/profile?linked");
        assertThat(linked("naver", "scm-other-old", id)).as("another SNS stays").isTrue();
        assertThat(connect(browser(), linkSent(id, "kakao", "scm-other-old@example.test"), "kakao", "88002")).isEqualTo("/my/profile?linked");
        assertThat(linked("kakao", "88002", id)).isTrue();
        assertThat(links.findUserId("kakao", "88001")).isEmpty();
        assertThat(connect(browser(), linkSent(id, "kakao", "scm-other-old@example.test"), "kakao", "88002"))
                .as("the very account they have").isEqualTo("/my/profile?linked");
        assertThat(links.findAllByUser_IdOrderByConnectedAtAsc(id)).hasSize(2);
    }

    @Test
    void aMailForOneSnsEndsTheOneForAnother() throws Exception {
        var id = member("scm-two");
        var naver = linkSent(id, "scm-two-new@example.test");
        linkSent(id, "kakao", "scm-two-new@example.test");
        assertThat(page(browser(), naver)).contains(SocialConnectService.LINK_INVALID);
        assertThat(JsonPath.<String>read(sendJson("GET", "/api/admin/members/" + id + "/account", BOSS, PASSWORD, "").body(),
                "$.socialMail.provider")).isEqualTo("kakao");
        assertThat(send(id, "nowhere", "scm-two-new@example.test").statusCode()).isEqualTo(400);
    }

    @Test
    void onlyTheNewestLinkWorksAndNoneAfterItWasTakenBack() throws Exception {
        var id = member("scm-again");
        var wrong = linkSent(id, "scm-wrong@example.test");
        var right = linkSent(id, "scm-right@example.test");
        assertThat(page(browser(), wrong)).contains(SocialConnectService.LINK_INVALID);
        var url = "/api/admin/members/" + id + "/social-mail";
        var shown = sendJson("GET", "/api/admin/members/" + id + "/account", BOSS, PASSWORD, "").body();
        assertThat(JsonPath.<String>read(shown, "$.socialMail.email")).startsWith("scm").contains("*").endsWith("@example.test");

        var browser = browser();
        var start = continuesTo(press(browser, right));
        assertThat(sendJson("DELETE", url, BOSS, PASSWORD, "").statusCode()).isEqualTo(200);
        PROVIDERS.nextUser("naver", new FakeSocialServer.User("scm-again-new", null, "새"));
        assertThat(finishAtProvider(browser, start)).as("taken back while they were at the SNS").isEqualTo(SocialConnectMails.PATH);
        assertThat(page(browser, SocialConnectMails.PATH)).contains(SocialConnectService.LINK_INVALID);
        assertThat(linked("naver", "scm-again-old", id)).isTrue();
        assertThat(profiles.findById(id).orElseThrow().getEmail()).isEqualTo("scm-again-old@example.test");
    }

    @Test
    void anSnsAccountOrAddressOfSomebodyElseIsRefusedAndTheLinkStillWorks() throws Exception {
        var id = member("scm-taken");
        member("scm-owner");
        var refused = send(id, "scm-owner-old@example.test");
        assertThat(refused.statusCode()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(refused.body()).contains("완전 삭제");

        var browser = browser();
        var path = linkSent(id, "scm-taken-new@example.test");
        assertThat(connect(browser, path, "naver", "scm-owner-old")).isEqualTo("/connect-sns?error=taken");
        assertThat(page(browser, "/connect-sns?error=taken")).contains("이미 다른 회원이 쓰고 있습니다").contains("scm-taken닉");
        assertThat(profiles.findById(id).orElseThrow().getEmail()).as("nothing changed").isEqualTo("scm-taken-old@example.test");

        var owner = users.findByUsername("scm-owner").orElseThrow().getId();
        transactionTemplate.executeWithoutResult(status -> profiles.findById(owner).orElseThrow().setEmail("scm-taken-new@example.test"));
        assertThat(connect(browser, "/connect-sns?error=taken", "naver", "scm-taken-new")).isEqualTo("/connect-sns?error=email");
        transactionTemplate.executeWithoutResult(status -> profiles.findById(owner).orElseThrow().setEmail("scm-owner-old@example.test"));
        assertThat(connect(browser, "/connect-sns?error=email", "naver", "scm-taken-new")).isEqualTo("/my/profile?linked");
    }

    @Test
    void anOrdinarySignInFromTheSameBrowserIsNotConnected() throws Exception {
        var id = member("scm-shared");
        var browser = browser();
        continuesTo(press(browser, linkSent(id, "scm-shared-new@example.test")));
        assertThat(signInWith(browser, "naver", new FakeSocialServer.User("scm-stranger", null, "남")))
                .as("somebody else signing in from the login page").isEqualTo("/register/social");
        assertThat(links.findUserId("naver", "scm-stranger")).isEmpty();
        assertThat(page(browser, SocialConnectMails.PATH)).contains(SocialConnectService.LINK_INVALID);
    }

    @Test
    void notForBlockedMembersAdministratorsOrWithoutTheMenu() throws Exception {
        var id = member("scm-blocked");
        var path = linkSent(id, "scm-blocked-new@example.test");
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE id = ?", id);
        assertThat(page(browser(), path)).contains(SocialConnectService.LINK_INVALID);
        assertThat(send(id, "scm-blocked-new@example.test").statusCode()).isEqualTo(400);
        assertThat(send(users.findByUsername(BOSS).orElseThrow().getId(), "scm-x@example.test").statusCode()).isEqualTo(404);
        assertThat(send(id, "not-an-address").statusCode()).isEqualTo(400);
        assertThat(page(browser(), SocialConnectMails.PATH + "?token=made-up")).contains(SocialConnectService.LINK_INVALID);
        assertThat(page(browser(), SocialConnectMails.PATH)).contains(SocialConnectService.LINK_INVALID);
    }
}
