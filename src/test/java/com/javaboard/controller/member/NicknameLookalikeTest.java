package com.javaboard.controller.member;

import com.javaboard.dto.common.NicknameLook;
import com.javaboard.initializer.member.NicknameKeyInitializer;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.service.member.MemberSocialService;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nobody takes a nickname that only reads the same as another member's, or one with characters that show nothing
 * (security review 2026-12-20). Usernames start "looklike-".
 */
class NicknameLookalikeTest extends WebIntegrationTest {

    private static final String PASSWORD = "Looklike!pass1";

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserProfileRepository profiles;
    @Autowired
    private NicknameKeyInitializer initializer;
    @Autowired
    private MemberSocialService social;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aNicknameThatReadsLikeAnotherMembersIsTaken() throws Exception {
        assertThat(signUp("looklike-first", "Looklike 원본").statusCode()).isEqualTo(302);
        assertThat(profiles.findByNickname("Looklike 원본").orElseThrow().getNicknameKey()).isEqualTo("looklike원본");

        int n = 0;
        for (var same : new String[] {"looklike 원본", "LOOKLIKE원본", "Ｌｏｏｋｌｉｋｅ 원본", "Look like 원본", "Looklike 원본\u0301"}) {
            var refused = signUp("looklike-copy" + n++, same);
            assertThat(refused.statusCode()).as(same).isEqualTo(200);
            assertThat(refused.body()).as(same).contains("이미 사용 중인 닉네임입니다.");
        }
        assertThat(userRepository.findByUsername("looklike-copy0")).isEmpty();
        assertThat(signUp("looklike-other", "Looklike 원본2").statusCode()).isEqualTo(302);
    }

    @Test
    void hiddenCharactersAndBlankNicknamesAreRefused() throws Exception {
        int n = 0;
        for (var hidden : new String[] {"looklike숨김\u200b", "looklike숨김\u00a0x", "\u3164\u3164", "\u2800\u2800\u2800"}) {
            var refused = signUp("looklike-hidden" + n++, hidden);
            assertThat(refused.statusCode()).as(hidden).isEqualTo(200);
            assertThat(refused.body()).as(hidden).contains(NicknameLook.HIDDEN_MESSAGE);
        }
        // One that turns the letters around is refused before the nickname's own rule, as in any text.
        assertThat(signUp("looklike-hidden" + n, "\u202elooklike뒤집기").body()).contains("글자 순서를 뒤집는 보이지 않는 문자는 넣을 수 없습니다.");
        assertThat(userRepository.findByUsername("looklike-hidden0")).isEmpty();
    }

    /** The box of who a message goes to takes several nicknames with commas between them. */
    @Test
    void aCommaAndTwoSpacesAreRefusedAndOneFromBeforeStaysUntilChanged() throws Exception {
        for (var comma : new String[] {"looklike,쉼표", "looklike，쉼표"}) {
            var refused = signUp("looklike-comma", comma);
            assertThat(refused.statusCode()).as(comma).isEqualTo(200);
            assertThat(refused.body()).as(comma).contains(NicknameLook.COMMA_MESSAGE);
        }
        assertThat(signUp("looklike-comma", "looklike  두칸").body()).contains(NicknameLook.SPACES_MESSAGE);
        assertThat(userRepository.findByUsername("looklike-comma")).isEmpty();

        var old = members().member("looklike-old-comma", PASSWORD, "looklike,옛쉼표").getId();
        jdbc.update("update user_profiles set email = 'looklike-old-comma@example.com' where user_id = ?", old);
        var token = appToken("looklike-old-comma", PASSWORD);
        var change = "{\"nickname\":\"%s\",\"email\":\"%s\",\"currentPassword\":\"" + PASSWORD + "\"}";
        assertThat(appCall("PUT", "/api/v1/me/profile", token, change.formatted("looklike,옛쉼표", "looklike-comma2@example.com"))
                .statusCode()).isEqualTo(200);
        var refused = appCall("PUT", "/api/v1/me/profile", token, change.formatted("looklike,새쉼표", "looklike-comma2@example.com"));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains(NicknameLook.COMMA_MESSAGE);
    }

    @Test
    void aNameFromAnSnsIsSuggestedOnlyWhenItMayBeUsed() {
        assertThat(social.suggestedForm(new SocialProfile("naver", "looklike-sns", null, "looklike  두  칸")).getNickname())
                .isEqualTo("looklike 두 칸");
        assertThat(social.suggestedForm(new SocialProfile("naver", "looklike-sns", null, "looklike,이름")).getNickname())
                .isNull();
    }

    @Test
    void profilesFromBeforeGetTheirKeyWhenTheApplicationStarts() throws Exception {
        assertThat(signUp("looklike-old", "Looklike 옛회원").statusCode()).isEqualTo(302);
        var id = userRepository.findByUsername("looklike-old").orElseThrow().getId();
        jdbc.update("update user_profiles set nickname_key = null where user_id = ?", id);

        initializer.run(null);

        assertThat(jdbc.queryForObject("select nickname_key from user_profiles where user_id = ?", String.class, id))
                .isEqualTo("looklike옛회원");
    }

    private java.net.http.HttpResponse<String> signUp(String username, String nickname) throws Exception {
        return submitForm(browser(), "/register", "/register",
                signUpFields(username, PASSWORD, nickname, username + "@example.com"));
    }
}
