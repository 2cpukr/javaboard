package com.javaboard.controller.site;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a public page (a {@link SitePage} handler method, or a whole controller) that may carry Google's scripts: Google
 * Analytics when the site sets it ({@code SiteAnalytics}) and AdSense units while one is shown ({@code BannerPageAdvice}).
 * Every other page leaves them out: sign-in, password reset, verification and unsubscribe links, the member's own pages
 * (my page, messages, notifications, scraps), search, forms and error pages (design review 04 S10), so Google never
 * gets their addresses (link tokens, search words). {@link PublicPages#isPublic} tells whether the current page is one.
 * A site repository marks its own public pages the same way.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AnalyticsPage {
}
