package com.javaboard.db.migration;

import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.member.verification.MailTemplates;
import com.javaboard.service.settings.SettingCache;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** V210 gives the members' mails their new words on a site that kept the old ones: the same a new site starts with. */
class V210MemberMailWordsTest extends SettingGroupMigrationTestSupport {

    private static final Map<String, String> OLD = Map.of(
            "mail.verification_subject", "[{사이트이름}] 이메일 인증",
            "mail.verification_body", "{사이트이름} 회원가입 이메일 인증입니다.\n\n아래 링크를 열어 인증을 마치세요. 링크는 {유효시간}시간 동안 한 번만 쓸 수 있습니다.\n\n{인증링크}\n\n가입하지 않았다면 이 메일을 무시하세요.",
            "mail.reauth_subject", "본인 확인 코드",
            "mail.reauth_body", "회원 정보를 바꾸거나 탈퇴하려면 아래 코드를 입력하세요. 코드는 {유효분}분 동안 한 번만 쓸 수 있습니다.\n\n확인 코드: {확인코드}\n\n직접 요청하지 않았다면 누군가 내 계정에 로그인했을 수 있습니다. 비밀번호를 정하거나 관리자에게 알리세요.",
            "mail.find_username_subject", "아이디 안내",
            "mail.find_username_body", "요청하신 아이디입니다.\n\n아이디: {아이디}\n\n로그인: {로그인링크}\n\n직접 요청하지 않았다면 이 메일을 무시하세요.",
            "mail.password_reset_subject", "비밀번호 재설정",
            "mail.password_reset_body", "아래 링크에서 새 비밀번호를 정하세요. 링크는 {유효시간}시간 동안 한 번만 쓸 수 있습니다.\n\n{재설정링크}\n\n직접 요청하지 않았다면 이 메일을 무시하세요. 비밀번호는 바뀌지 않습니다.");

    V210MemberMailWordsTest() {
        super("209", "210");
    }

    @Test
    void theOldWordsBecomeTheNewDefaults() {
        migrate("v210-old", "");
        var cache = Mockito.mock(SettingCache.class);
        var verification = new EmailVerificationSettings(cache);
        var defaults = Stream.concat(verification.siteSettings().stream(), new MailTemplates(cache, verification).siteSettings().stream())
                .filter(setting -> OLD.containsKey(setting.key())).toList();
        assertThat(defaults).hasSize(8).allSatisfy(setting -> assertThat(value(setting.key())).as(setting.key())
                .isEqualTo(setting.defaultValue()).isNotEqualTo(OLD.get(setting.key())).contains("{사이트이름}"));
        assertThat(value("mail.verification_body")).isEqualTo("안녕하세요.\n\n{사이트이름} 입니다.\n\n회원가입 이메일 인증은 아래 링크를 클릭하면 됩니다.\n"
                + "링크는 {유효시간}시간 동안 한 번만 쓸 수 있습니다.\n\n{인증링크}\n\n가입하지 않았다면 이 메일을 무시하면 됩니다.");
    }

    @Test
    void wordsOfTheSitesOwnStay() {
        migrate("v210-own", " 감사합니다.");
        assertThat(OLD).allSatisfy((key, words) -> assertThat(value(key)).isEqualTo(words + " 감사합니다."));
    }

    /** A site whose mails have the old words, with {@code own} after them. */
    private void migrate(String name, String own) {
        var migrate = site(name, "메일");
        OLD.forEach((key, words) -> {
            settings("메일", key);
            set(key, words + own);
        });
        migrate.run();
    }
}
