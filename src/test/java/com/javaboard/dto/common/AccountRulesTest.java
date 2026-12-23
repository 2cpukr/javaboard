package com.javaboard.dto.common;

import com.javaboard.dto.admin.AdminUserCreateRequest;
import com.javaboard.dto.admin.AdminUserUpdateRequest;
import com.javaboard.dto.member.MemberCreateRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Every request that sets a password or username applies the same rules. */
class AccountRulesTest {

    private static jakarta.validation.ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"S3cure!pass", "a1!aaaaa", "Pa55word#"})
    void strongPasswordsAreAcceptedEverywhere(String password) {
        for (var request : requestsWithPassword(password)) {
            assertThat(invalidFields(request)).as(request.getClass().getSimpleName()).doesNotContain("password");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"aaaaaaaa", "12345678", "password1", "pass!word", "1234!@#$", "a1!aaaa", "S3cure pass!",
            "S3cure!비밀번호"})
    void weakOrMalformedPasswordsAreRefusedEverywhere(String password) {
        for (var request : requestsWithPassword(password)) {
            assertThat(invalidFields(request)).as(request.getClass().getSimpleName() + " / " + password).contains("password");
        }
    }

    @Test
    void passwordsMayBeUpTo72Characters() {
        // BCrypt only reads the first 72 bytes, so longer passwords are refused rather than silently cut.
        for (var request : requestsWithPassword("x1~" + "y".repeat(69))) {
            assertThat(invalidFields(request)).doesNotContain("password");
        }
        for (var request : requestsWithPassword("x1~" + "y".repeat(70))) {
            assertThat(invalidFields(request)).contains("password");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "-abc", "ab cd", "abc$d", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void badUsernamesAreRefusedForAdminsAndMembers(String username) {
        assertThat(invalidFields(new AdminUserCreateRequest(username, "S3cure!pass", "규칙관리자", "a@example.com", false))).contains("username");
        assertThat(invalidFields(new MemberCreateRequest(username, "S3cure!pass", "m@example.com", "닉네임", List.of())))
                .contains("username");
    }

    private static List<Object> requestsWithPassword(String password) {
        return List.of(new AdminUserCreateRequest("rules-admin", password, "규칙관리자", "a@example.com", false),
                new AdminUserUpdateRequest("규칙관리자", "a@example.com", password, null),
                new MemberCreateRequest("rules-member", password, "m@example.com", "닉네임", List.of()));
    }

    private static Set<String> invalidFields(Object request) {
        return validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }
}
