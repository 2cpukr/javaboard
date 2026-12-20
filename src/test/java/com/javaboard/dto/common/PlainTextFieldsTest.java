package com.javaboard.dto.common;

import com.javaboard.dto.member.ProfileForm;
import com.javaboard.dto.policy.PolicyUpdateRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ConstraintViolation;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Nicknames and administrators' texts refuse control characters too ({@link PlainText}), the way posts do. */
class PlainTextFieldsTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void aNicknameRefusesControlCharactersAndLineBreaks() {
        assertThat(messages(validator.validate(new ProfileForm("가\u0000나", "plain@example.com"))))
                .contains("닉네임에 줄바꿈이나 제어 문자는 넣을 수 없습니다.");
        assertThat(messages(validator.validate(new ProfileForm("가\n나", "plain@example.com"))))
                .contains("닉네임에 줄바꿈이나 제어 문자는 넣을 수 없습니다.");
        assertThat(messages(validator.validate(new ProfileForm("보통 닉네임", "plain@example.com")))).isEmpty();
    }

    @Test
    void aPolicyKeepsLineBreaksButNotOtherControlCharacters() {
        assertThat(messages(validator.validate(new PolicyUpdateRequest("제1조\n\t목적")))).isEmpty();
        assertThat(messages(validator.validate(new PolicyUpdateRequest("제1조\u001b[31m"))))
                .containsExactly("본문에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.");
    }

    private static Set<String> messages(Set<? extends ConstraintViolation<?>> violations) {
        return violations.stream().map(ConstraintViolation::getMessage).collect(java.util.stream.Collectors.toSet());
    }
}
