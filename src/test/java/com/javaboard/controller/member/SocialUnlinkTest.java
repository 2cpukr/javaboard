package com.javaboard.controller.member;

import com.javaboard.domain.member.UserOAuthAccount;
import com.javaboard.dto.member.WithdrawForm;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.member.MemberPurgeService;
import com.javaboard.service.member.MemberSelfService;
import com.javaboard.service.outbox.OutboxQueue;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.SocialWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A member who leaves is no longer connected at the SNS either (Kakao, Apple), however they leave; here the link stays
 * until the purge, so they cannot sign up anew with the same account. SNS ids start with "unl-" or 7790 (Kakao's are numbers).
 */
class SocialUnlinkTest extends SocialWebTest {

    private static final String PASSWORD = "Member!pass1";

    @Autowired
    private UserRepository users;

    @Autowired
    private UserOAuthAccountRepository links;

    @Autowired
    private MemberSelfService self;

    @Autowired
    private MemberPurgeService purges;

    @Autowired
    private OutboxQueue queue;

    private UserOAuthAccount link(String provider, String id) {
        return links.findByProviderAndProviderUserId(provider, id).orElseThrow();
    }

    /** Signs up through the SNS; the member's id. */
    private Long signedUp(String provider, String id) throws Exception {
        var browser = browser();
        assertThat(signInWith(browser, provider, new FakeSocialServer.User(id, id + "@example.com", "끊기" + id)))
                .isEqualTo("/register/social");
        assertThat(location(submitForm(browser, "/register/social", "/register/social", socialSignUp("끊기" + id, id + "@example.com"))))
                .isEqualTo("/");
        return link(provider, id).getUser().getId();
    }

    /** The outbox works in the background. */
    private static void eventually(BooleanSupplier done) throws InterruptedException {
        var end = Instant.now().plus(Duration.ofSeconds(10));
        while (!done.getAsBoolean() && Instant.now().isBefore(end)) {
            Thread.sleep(20);
        }
        assertThat(done.getAsBoolean()).isTrue();
    }

    private long waiting() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs WHERE kind = 'SNS_UNLINK'", Long.class);
    }

    @Test
    void withdrawingEndsTheConnectionsAtKakaoAndApple() throws Exception {
        var id = signedUp("apple", "unl-self");
        assertThat(link("apple", "unl-self").getRevokeToken()).isNotBlank();
        links.save(new UserOAuthAccount(users.getReferenceById(id), "kakao", "779001", null));
        links.save(new UserOAuthAccount(users.getReferenceById(id), "naver", "unl-self-n", null));

        self.withdraw(id, new WithdrawForm(), member -> true);

        eventually(() -> PROVIDERS.unlinked("apple", "unl-self") && PROVIDERS.unlinked("kakao", "779001"));
        eventually(() -> waiting() == 0);
        assertThat(link("apple", "unl-self").getRevokeToken()).as("used up").isNull();
        assertThat(signInWith(browser(), "kakao", new FakeSocialServer.User("779001", null, "다시")))
                .as("no new sign-up with the same account").isEqualTo("/login?error=social-unavailable");
    }

    @Test
    void soDoAnAdministratorWithdrawingTheMemberAndAnUnfinishedSignUp() throws Exception {
        var id = signedUp("kakao", "779002");
        menuAdmin("unl-boss", PASSWORD);
        assertThat(sendJson("DELETE", "/api/admin/members/" + id, "unl-boss", PASSWORD, "").statusCode()).isBetween(200, 204);
        eventually(() -> PROVIDERS.unlinked("kakao", "779002"));

        var unfinished = signedUp("kakao", "779003");
        jdbcTemplate.update("UPDATE users SET signup_pending = TRUE, member_level = 1 WHERE id = ?", unfinished);
        jdbcTemplate.update("UPDATE user_profiles SET email_verified = FALSE, email_verified_at = NULL WHERE user_id = ?", unfinished);
        assertThat(purges.cancelUnverified(unfinished, Instant.now().plusSeconds(1))).isTrue();
        eventually(() -> PROVIDERS.unlinked("kakao", "779003"));
    }

    /** Somebody no longer connected is done, not a failure to try again; and a member who is back keeps the connection. */
    @Test
    void anEndedConnectionIsDoneAndAMemberWhoIsBackStaysConnected() throws Exception {
        signedUp("kakao", "779004");
        queue.add("SNS_UNLINK", "kakao\n779004\n");
        queue.add("SNS_UNLINK", "kakao\n779005\n");
        eventually(() -> PROVIDERS.unlinked("kakao", "779005"));
        queue.add("SNS_UNLINK", "kakao\n779005\n");
        eventually(() -> waiting() == 0);
        assertThat(PROVIDERS.unlinked("kakao", "779004")).isFalse();
    }
}
