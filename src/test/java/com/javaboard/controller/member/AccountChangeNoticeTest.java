package com.javaboard.controller.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.member.AccountService;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithRecordedMail;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The mails telling a member that their password or email changed (a recording mail sender instead of SMTP): to the
 * verified address only, the email notice to the address the account had before, without the username or the new
 * values, and nothing when the change is undone. Usernames start with "acn-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
class AccountChangeNoticeTest extends BoardWebTest {

    @Autowired
    private AccountService accounts;

    @Autowired
    private UserProfileRepository profiles;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            for (var name : List.of("acn-password", "acn-email", "acn-unverified", "acn-undone")) {
                var profile = new UserProfile(userRepository.save(new User(name, passwordEncoder.encode(PASSWORD))), name + "닉");
                profile.setEmail(name + "@example.test");
                profile.setEmailVerified(!name.equals("acn-unverified"));
                entityManager.persist(profile);
            }
        });
    }

    @BeforeEach
    void clearMail() {
        RecordingMail.clear();
    }

    private User user(String username) {
        return userRepository.findByUsername(username).orElseThrow();
    }

    @Test
    void aPasswordChangeIsToldToTheVerifiedEmail() {
        transactionTemplate.executeWithoutResult(status -> accounts.changePassword(user("acn-password"), "Changed!pass2"));

        assertThat(RecordingMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.getTo()).containsExactly("acn-password@example.test");
            assertThat(mail.getSubject()).contains("비밀번호가 변경되었습니다").doesNotContain("{");
            assertThat(mail.getText()).contains("비밀번호 찾기").doesNotContain("{", "acn-password", "Changed!pass2");
        });
    }

    @Test
    void anEmailChangeIsToldToTheAddressItHadBefore() {
        transactionTemplate.executeWithoutResult(status ->
                accounts.changeEmail(profiles.findById(user("acn-email").getId()).orElseThrow(), "acn-new@example.test"));

        assertThat(RecordingMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.getTo()).containsExactly("acn-email@example.test");
            assertThat(mail.getSubject()).contains("이메일 주소가 변경되었습니다");
            assertThat(mail.getText()).doesNotContain("{", "acn-new@example.test", "acn-email");
        });
        // The new address is unverified, so a second change tells nobody.
        RecordingMail.clear();
        transactionTemplate.executeWithoutResult(status ->
                accounts.changeEmail(profiles.findById(user("acn-email").getId()).orElseThrow(), "acn-newer@example.test"));
        assertThat(RecordingMail.SENT).isEmpty();
    }

    @Test
    void anUnverifiedAddressGetsNoNoticeAndTheSameEmailIsNoChange() {
        transactionTemplate.executeWithoutResult(status -> {
            accounts.changePassword(user("acn-unverified"), "Changed!pass2");
            accounts.changeEmail(profiles.findById(user("acn-password").getId()).orElseThrow(), "acn-password@example.test");
        });

        assertThat(RecordingMail.SENT).isEmpty();
    }

    @Test
    void aChangeThatIsUndoneSendsNothing() {
        transactionTemplate.executeWithoutResult(status -> {
            accounts.changePassword(user("acn-undone"), "Changed!pass2");
            status.setRollbackOnly();
        });

        assertThat(RecordingMail.SENT).isEmpty();
    }
}
