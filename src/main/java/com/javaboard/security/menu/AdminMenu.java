package com.javaboard.security.menu;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The admin menu a controller belongs to (its page and its API share one key, e.g. {@code members}). Every request
 * to {@code /admin/**} and {@code /api/admin/**} is checked against it by {@link AdminMenuInterceptor}: reading
 * (GET, HEAD) needs READ on the menu and anything else needs MANAGE, granted per administrator ({@link
 * AdminMenuAccess}); super administrators may do everything. A controller without it is refused.
 * <p>
 * One controller of each menu gives its {@link #label()}, which names the menu in the sidebar and permission
 * settings, with its {@link #icon()}, starting {@link #group()} and {@link #order()}; a new menu needs nothing more
 * ({@link AdminMenuRegistry} collects them, and a menu new to the database goes last in its starting group).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AdminMenu {

    /** For a controller whose permission depends on what it is asked about; its service checks it instead. */
    String CHECKED_BY_SERVICE = "*";

    /** The menu key, also the {@code acl_policies.resource_key} of its rules (resource type {@code ADMIN_MENU}). */
    String value();

    /** The menu's name in permission settings; given once per menu. */
    String label() default "";

    /** Whether every administrator may use it without a permission (the dashboard, where sign-in lands). */
    boolean everyAdmin() default false;

    /** Whether only super administrators may use it (never granted per administrator, hidden from the others). */
    boolean superAdminOnly() default false;

    /**
     * Whether administrators trusted to give menu permissions ({@code admin_users.menu_granter}) may look at a menu
     * that is otherwise only for super administrators; changing it stays refused.
     */
    boolean openToGranters() default false;

    /** The sidebar icon: Heroicons (MIT) outline path data, several paths separated by {@code |}; given with the label. */
    String icon() default "";

    /** The sidebar group the menu starts in before administrators arrange it; empty = above every group. */
    String group() default "";

    /**
     * For a menu that comes with an update and belongs beside another: that menu's key. On a site already in use it then
     * joins its starting group, right behind that menu, instead of waiting under 미분류 to be put in a group.
     */
    String after() default "";

    /** The menu's starting place in the sidebar (groups start in the order of their first menu). */
    int order() default 0;
}
