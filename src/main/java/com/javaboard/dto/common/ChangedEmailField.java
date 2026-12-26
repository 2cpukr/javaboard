package com.javaboard.dto.common;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * {@link EmailField} for the forms that change an account: one that never had an email may be saved without it. Emptying
 * the email of an account that has one is refused where it is saved ({@code AccountService.changeEmail}).
 */
@Email(message = AccountRules.EMAIL_MESSAGE)
@Size(max = 120, message = AccountRules.EMAIL_MESSAGE)
@Constraint(validatedBy = {})
@Documented
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ChangedEmailField {

    String message() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
