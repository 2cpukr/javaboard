package com.javaboard.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A member's request that changes their account: it runs only while the member's confirmation ({@link ReauthSession})
 * lasts, otherwise {@link ReauthRequiredInterceptor} sends the browser to {@link #value()}, which asks for it first.
 * A handler that should not need it just leaves the annotation off.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface ReauthRequired {

    /** The page that asks for the confirmation and that the member comes back to. */
    ReauthTarget value() default ReauthTarget.EDIT;
}
