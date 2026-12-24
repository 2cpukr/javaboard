package com.javaboard.service.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.EmailField;
import com.javaboard.service.member.AccountBoxRules.BoxRule;
import jakarta.validation.Validation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** What a box tells when it is left agrees with what the server takes when the form is sent. */
class AccountBoxRulesTest {

    private static final String LONG = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    private final AccountBoxRules rules = new AccountBoxRules(null);

    private record Email(@EmailField String email) {
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "abcd", "java1111", "Java1111", ".abcd", "-abcd", "a._-", "ab cd", "한글아이디", "abc!d", LONG})
    void username(String username) {
        assertThat(holds(rules.of("username"), username))
                .isEqualTo(AccountRules.normalizeUsername(username).matches(AccountRules.USERNAME_PATTERN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abcdefgh", "abcd1234", "abcd123!", "ABCD123~", "1234567!", "ab1!", "abcd 123!", "비밀번호abc1!", "!!!!!!!!",
            LONG + "1!aaaaaaaaaaa", LONG + "1!aaaaaaaaaa", LONG + "1!"})
    void password(String password) {
        assertThat(holds(rules.of("password"), password)).isEqualTo(password.matches(AccountRules.PASSWORD_PATTERN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"member", "member@", "@example.com", "member@example.com", "a.b+c@mail.example.co.kr", "a..b@example.com",
            "a@b@example.com", "a b@example.com", "a,b@example.com", "member@example..com", "member@mailhost"})
    void email(String email) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(holds(rules.of("email"), email))
                    .isEqualTo(factory.getValidator().validate(new Email(email)).isEmpty());
        }
    }

    private static boolean holds(List<BoxRule> rules, String text) {
        return rules.stream().allMatch(rule -> Pattern.compile(rule.pattern()).matcher(text).find());
    }
}
