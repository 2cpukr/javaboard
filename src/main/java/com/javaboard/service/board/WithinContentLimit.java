package com.javaboard.service.board;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A post's text (or, with {@code document}, its web editor document) within the site's length limit
 * ({@link ArticleContentLimit}); null passes.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = WithinContentLimitValidator.class)
public @interface WithinContentLimit {

    String message() default "내용이 너무 깁니다.";

    /** The editor document (JSON) instead of the text. */
    boolean document() default false;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
