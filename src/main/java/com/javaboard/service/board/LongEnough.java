package com.javaboard.service.board;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Text with at least the site's minimum of characters that show for its kind ({@link MinimumLengths}); null and text
 * that shows nothing pass (that is "empty", for {@code @VisibleText}).
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = LongEnoughValidator.class)
public @interface LongEnough {

    MinimumLengths.Kind value();

    String message() default "내용이 너무 짧습니다.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
