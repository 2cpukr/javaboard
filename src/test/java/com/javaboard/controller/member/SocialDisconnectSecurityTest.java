package com.javaboard.controller.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserOAuthAccount;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.member.MemberAccountAdminService;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.SocialWebTest;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Anyone can reach the addresses Naver, Kakao and Apple report a disconnected person to, so only a proven notice changes a
 * link, and never the member's last way to sign in. Notices are made here as Naver's login guide (4.4) and Kakao's
 * and Apple's documents describe them. Usernames start with "sds-".
 */
class SocialDisconnectSecurityTest extends SocialWebTest {

    private static final String NAVER = "/webhooks/social/naver";
    private static final String KAKAO = "/webhooks/social/kakao";
    private static final String KAKAO_KEY = "KakaoAK " + FakeSocialServer.KAKAO_ADMIN_KEY;

    @Autowired
    private UserRepository users;

    @Autowired
    private UserOAuthAccountRepository links;

    @Autowired
    private MemberAccountAdminService adminAccounts;

    @Autowired
    private MemberSocialService social;

    /** A member linked to these SNSs, each account id {@code <username>-<provider>}. */
    private User member(String username, boolean password, String... providers) {
        var user = members().member(username, "Member!pass1", username + "닉");
        if (!password) {
            user.setPasswordHash(null);
            user = users.save(user);
        }
        for (var provider : providers) {
            links.save(new UserOAuthAccount(user, provider, username + "-" + provider, null));
        }
        return user;
    }

    private UserOAuthAccount link(User user, String provider) {
        return links.findByUser_IdAndProvider(user.getId(), provider).orElse(null);
    }

    private int report(String path, String authorization, Map<String, String> fields) throws Exception {
        var request = request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(BodyPublishers.ofString(fields.entrySet().stream()
                        .map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
                        .collect(Collectors.joining("&"))));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        var answer = send(request);
        assertThat(answer.headers().allValues("set-cookie")).as("no session").isEmpty();
        return answer.statusCode();
    }

    private int kakao(String userId) throws Exception {
        return report(KAKAO, KAKAO_KEY, Map.of("app_id", "1", "user_id", userId, "referrer_type", "UNLINK_FROM_APPS"));
    }

    private int naver(String userId) throws Exception {
        return report(NAVER, null, naverNotice(userId, FakeSocialServer.CLIENT_SECRET, Instant.now()));
    }

    private static Map<String, String> naverNotice(String userId, String secret, Instant at) throws Exception {
        var key = MessageDigest.getInstance("MD5").digest(secret.getBytes(StandardCharsets.UTF_8));
        var iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        var cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        var sealed = cipher.doFinal(userId.getBytes(StandardCharsets.UTF_8));
        var whole = new byte[iv.length + sealed.length];
        System.arraycopy(iv, 0, whole, 0, iv.length);
        System.arraycopy(sealed, 0, whole, iv.length, sealed.length);
        var base64 = Base64.getUrlEncoder().withoutPadding();
        var fields = new LinkedHashMap<String, String>();
        fields.put("clientId", "naver-client");
        fields.put("encryptUniqueId", base64.encodeToString(whole));
        fields.put("timestamp", String.valueOf(at.getEpochSecond()));
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        fields.put("signature", base64.encodeToString(mac.doFinal(("clientId=" + fields.get("clientId") + "&encryptUniqueId="
                + fields.get("encryptUniqueId") + "&timestamp=" + fields.get("timestamp")).getBytes(StandardCharsets.UTF_8))));
        return fields;
    }

    @Test
    void naversNoticeCountsOnlyWithItsOwnFreshSignature() throws Exception {
        var user = member("sds-naver", true, "naver");
        var id = "sds-naver-naver";
        var notice = naverNotice(id, FakeSocialServer.CLIENT_SECRET, Instant.now());
        var other = new LinkedHashMap<>(notice);
        other.put("encryptUniqueId", naverNotice(id, FakeSocialServer.CLIENT_SECRET, Instant.now()).get("encryptUniqueId"));
        assertThat(report(NAVER, null, Map.of())).isEqualTo(403);
        assertThat(report(NAVER, null, other)).as("another person than signed").isEqualTo(403);
        assertThat(report(NAVER, null, naverNotice(id, "a-guess", Instant.now()))).as("another secret").isEqualTo(403);
        assertThat(report(NAVER, null, naverNotice(id, FakeSocialServer.CLIENT_SECRET, Instant.now().minusSeconds(3600))))
                .as("sent again later").isEqualTo(403);
        assertThat(link(user, "naver")).isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs WHERE detail = 'SOCIAL_DISCONNECT_UNPROVEN' AND path = ?",
                Long.class, NAVER)).isEqualTo(4);

        assertThat(report(NAVER, null, notice)).isEqualTo(204);
        assertThat(link(user, "naver")).as("the member has a password").isNull();
    }

    @Test
    void kakaosNoticeCountsOnlyWithTheAdminKey() throws Exception {
        var user = member("sds-kakao", true, "kakao");
        var fields = Map.of("app_id", "1", "user_id", "sds-kakao-kakao", "referrer_type", "ACCOUNT_DELETE");
        assertThat(report(KAKAO, null, fields)).isEqualTo(403);
        assertThat(report(KAKAO, "KakaoAK guess", fields)).isEqualTo(403);
        assertThat(report(KAKAO, "KakaoAK ", fields)).isEqualTo(403);
        assertThat(link(user, "kakao")).isNotNull();
        assertThat(report(KAKAO, KAKAO_KEY, fields)).isEqualTo(200);
        assertThat(link(user, "kakao")).isNull();
    }

    private int apple(String body) throws Exception {
        return send(request("/webhooks/social/apple").header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(body))).statusCode();
    }

    @Test
    void applesNoticeCountsOnlyWithItsSignatureAndNotForAConnectionMadeAfterIt() throws Exception {
        var user = member("sds-apple", true, "apple");
        var id = "sds-apple-apple";
        assertThat(apple("")).isEqualTo(403);
        assertThat(apple("{\"payload\":\"a.b.c\"}")).isEqualTo(403);
        assertThat(apple(PROVIDERS.forgedAppleNotice(id))).as("another key").isEqualTo(403);
        assertThat(apple(PROVIDERS.appleNotice("email-disabled", id, Instant.now().plusSeconds(1)))).isEqualTo(200);
        assertThat(apple(PROVIDERS.appleNotice("consent-revoked", id, Instant.now().minusSeconds(3600))))
                .as("linked again since").isEqualTo(200);
        assertThat(link(user, "apple")).isNotNull();

        assertThat(apple(PROVIDERS.appleNotice("consent-revoked", id, Instant.now().plusSeconds(1)))).isEqualTo(200);
        assertThat(link(user, "apple")).as("the member has a password").isNull();

        var only = member("sds-apple-only", false, "apple");
        assertThat(apple(PROVIDERS.appleNotice("account-deleted", "sds-apple-only-apple", Instant.now().plusSeconds(1)))).isEqualTo(200);
        assertThat(link(only, "apple").getDisconnectedAt()).isNotNull();
    }

    @Test
    void theAnswerDoesNotTellWhoIsAMemberAndOtherSnssAreNotHeard() throws Exception {
        assertThat(kakao("sds-nobody")).isEqualTo(200);
        assertThat(naver("sds-nobody")).isEqualTo(204);
        assertThat(report("/webhooks/social/google", KAKAO_KEY, Map.of("user_id", "x"))).isEqualTo(404);
    }

    @Test
    void theLastWayToSignInStaysMarkedUntilTheMemberSignsInWithItAgain() throws Exception {
        var user = member("sds-only", false, "naver", "kakao");
        assertThat(kakao("sds-only-kakao")).isEqualTo(200);
        assertThat(link(user, "kakao")).as("Naver is left").isNull();

        assertThat(naver("sds-only-naver")).isEqualTo(204);
        var first = link(user, "naver").getDisconnectedAt();
        assertThat(first).isNotNull();
        assertThat(adminAccounts.view(user.getId()).disconnected()).containsOnlyKeys("naver");
        assertThat(naver("sds-only-naver")).as("told twice").isEqualTo(204);
        assertThat(link(user, "naver").getDisconnectedAt()).isEqualTo(first);
        assertThat(jdbcTemplate.queryForList("SELECT detail FROM admin_audit_logs WHERE action = 'MEMBER_SOCIAL_DISCONNECTED' AND target_id = ? ORDER BY id",
                String.class, String.valueOf(user.getId()))).containsExactly(
                "system=true, provider=kakao, linkKept=false", "system=true, provider=naver, linkKept=true");

        // Signing in with the same Naver account goes on with the same member.
        signInWith(browser(), "naver", new FakeSocialServer.User("sds-only-naver", "sds-only@example.com", "sds"));
        assertThat(link(user, "naver").getDisconnectedAt()).isNull();
        assertThat(link(user, "naver").getLastLoginAt()).isNotNull();
        assertThat(adminAccounts.view(user.getId()).disconnected()).isEmpty();
    }

    @Test
    void aMarkedLinkIsNoOtherWayToSignIn() throws Exception {
        var user = member("sds-marked", false, "naver");
        assertThat(naver("sds-marked-naver")).isEqualTo(204);
        links.save(new UserOAuthAccount(user, "kakao", "sds-marked-kakao", null));
        ThrowingCallable unlink = () -> social.unlink(user.getId(), "kakao");
        assertThatThrownBy(unlink).hasMessage(MemberSocialService.LAST_SIGN_IN_METHOD);
        assertThat(kakao("sds-marked-kakao")).isEqualTo(200);
        assertThat(link(user, "kakao").getDisconnectedAt()).isNotNull();
    }

    /** Else a blocked person would end the connection at Naver and sign up anew with the same account. */
    @Test
    void aBlockedMembersLinkStays() throws Exception {
        var user = member("sds-blocked", true, "naver");
        user.setStatus(MemberStatus.BLOCKED);
        users.save(user);
        assertThat(naver("sds-blocked-naver")).isEqualTo(204);
        assertThat(link(user, "naver").getDisconnectedAt()).isNotNull();
    }
}
