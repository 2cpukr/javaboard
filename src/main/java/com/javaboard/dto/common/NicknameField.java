package com.javaboard.dto.common;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The 닉네임 rule of the site's member forms ({@link AccountRules}), with its Korean messages. The most characters is a
 * site setting, checked by {@code NicknameLengthLimit} where the nickname is saved; 80 here is the column's size.
 */
@NotBlank(message = "닉네임을 입력하세요.")
@PlainText(message = "닉네임에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
@Size(min = 2, max = 80, message = AccountRules.NICKNAME_MESSAGE)
@Constraint(validatedBy = {})
@Documented
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface NicknameField {

    String message() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
