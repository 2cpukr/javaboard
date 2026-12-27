package com.javaboard.dto.common;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Text people type into a page: no control characters (NUL, escape, ...), which PostgreSQL refuses to store (NUL)
 * or which only hide or garble text, and nothing that shows as something else than it is ({@link MisleadingText}, with
 * its own message). {@code multiline} text keeps line breaks and tabs. {@code null} passes.
 */
@Constraint(validatedBy = PlainTextValidator.class)
@Documented
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface PlainText {

    /** Whether line breaks ({@code \n}, {@code \r}) and tabs are allowed. */
    boolean multiline() default false;

    String message() default "입력할 수 없는 문자(제어 문자)가 들어 있습니다.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
