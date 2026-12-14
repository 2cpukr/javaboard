package com.javaboard.service.board;

import com.javaboard.service.settings.TextLengthLimit;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A member's text within the site's length limit for its kind ({@link #limit()}, a {@link TextLengthLimit} bean;
 * a post by default), or with {@code document} a post's web editor document within its own ceiling; null passes.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = WithinContentLimitValidator.class)
public @interface WithinContentLimit {

    String message() default "내용이 너무 깁니다.";

    /** Which limit: the bean of this class. */
    Class<? extends TextLengthLimit> limit() default ArticleContentLimit.class;

    /** The post's editor document (JSON) instead of the text. */
    boolean document() default false;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
