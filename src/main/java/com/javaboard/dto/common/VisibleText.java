package com.javaboard.dto.common;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Text that must show something: like {@code @NotBlank}, but text of only full-width or no-break spaces, zero-width
 * characters or blank letters (Hangul filler) is empty too ({@link HiddenCharacters#showsNothing}; user decision
 * 2026-12-20: "그런 글자만 넣는거도 공백"). {@code null} fails.
 */
@Constraint(validatedBy = VisibleTextValidator.class)
@Documented
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface VisibleText {

    String message() default "내용을 입력하세요.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
