package com.javaboard.controller.site;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a public page (a {@link SitePage} handler method, or a whole controller) that may carry Google Analytics when
 * the site sets it ({@code SiteAnalytics}). Every other page leaves it out: sign-in, password reset and verification
 * links, the member's own pages (my page, messages, notifications, scraps), search, forms and error pages (design
 * review 04 S10). A site repository marks its own public pages the same way.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AnalyticsPage {
}
