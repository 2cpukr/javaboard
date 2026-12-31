package com.javaboard.security.menu;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.util.ClassUtils;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The admin menus, collected from the {@link AdminMenu} annotations of the controllers at startup: each key with
 * its label, icon and starting place, the menus open to every administrator or only to super administrators, and
 * each controller's menu (for {@link AdminMenuInterceptor}). Startup fails when a menu has no label or two, or a
 * labelled menu no icon.
 */
@Component
public class AdminMenuRegistry implements SmartInitializingSingleton {

    /**
     * A menu: its key, label, sidebar icon (path data separated by {@code |}), starting group (empty = above every
     * group), the menu it goes behind on a site already in use (empty = none) and starting order.
     */
    public record Menu(String key, String label, String icon, String startingGroup, String after, int order) {
    }

    private final ApplicationContext context;
    private Map<String, Menu> menus = Map.of();
    private Set<String> openToEveryAdmin = Set.of();
    private Set<String> superAdminOnly = Set.of();
    private Set<String> openToGranters = Set.of();
    private Map<Class<?>, AdminMenu> byController = Map.of();

    public AdminMenuRegistry(ApplicationContext context) {
        this.context = context;
    }

    @Override
    public void afterSingletonsInstantiated() {
        var found = new HashMap<String, Menu>();
        var open = new HashSet<String>();
        var superOnly = new HashSet<String>();
        var toGranters = new HashSet<String>();
        var keys = new HashSet<String>();
        var controllers = new HashMap<Class<?>, AdminMenu>();
        for (var bean : context.getBeansWithAnnotation(Controller.class).values()) {
            var type = ClassUtils.getUserClass(bean);
            var menu = AnnotatedElementUtils.findMergedAnnotation(type, AdminMenu.class);
            if (menu == null) {
                continue;
            }
            controllers.put(type, menu);
            if (AdminMenu.CHECKED_BY_SERVICE.equals(menu.value())) {
                continue;
            }
            keys.add(menu.value());
            if (menu.everyAdmin()) {
                open.add(menu.value());
            }
            if (menu.superAdminOnly()) {
                superOnly.add(menu.value());
            }
            if (menu.openToGranters()) {
                toGranters.add(menu.value());
            }
            if (menu.label().isEmpty()) {
                continue;
            }
            if (menu.icon().isBlank()) {
                throw new IllegalStateException("Admin menu '" + menu.value() + "' has no icon");
            }
            var declared = new Menu(menu.value(), menu.label(), menu.icon(), menu.group(), menu.after(), menu.order());
            if (found.put(menu.value(), declared) != null) {
                throw new IllegalStateException("Admin menu '" + menu.value() + "' has more than one label");
            }
        }
        keys.removeAll(found.keySet());
        if (!keys.isEmpty()) {
            throw new IllegalStateException("Admin menus without a label: " + keys);
        }
        var ordered = new LinkedHashMap<String, Menu>();
        found.values().stream().sorted(Comparator.comparingInt(Menu::order).thenComparing(Menu::key))
                .forEach(menu -> ordered.put(menu.key(), menu));
        this.menus = java.util.Collections.unmodifiableMap(ordered);
        this.openToEveryAdmin = Set.copyOf(open);
        this.superAdminOnly = Set.copyOf(superOnly);
        this.openToGranters = Set.copyOf(toGranters);
        this.byController = Map.copyOf(controllers);
    }

    /** The menu a controller declares, or empty when it declares none. */
    public Optional<AdminMenu> menuOf(Class<?> controller) {
        return Optional.ofNullable(byController.get(controller));
    }

    /** A menu's label; fails for a key no controller declares (e.g. a typo in the sidebar). */
    public String label(String key) {
        return require(key).label();
    }

    /** The menu with this key; fails for a key no controller declares, so a typo is not mistaken for "no access". */
    public Menu require(String key) {
        return find(key).orElseThrow(() -> new IllegalArgumentException("Unknown admin menu: " + key));
    }

    /** Every menu in its starting order. */
    public List<Menu> all() {
        return List.copyOf(menus.values());
    }

    /** The menus granted per administrator (not those open to every administrator or only to super administrators). */
    public List<Menu> grantable() {
        return menus.values().stream().filter(menu -> isGrantable(menu.key()))
                .sorted(Comparator.comparing(Menu::key)).toList();
    }

    public boolean isGrantable(String key) {
        return !openToEveryAdmin.contains(key) && !superAdminOnly.contains(key);
    }

    public Optional<Menu> find(String key) {
        return Optional.ofNullable(menus.get(key));
    }

    public boolean openToEveryAdmin(String key) {
        return openToEveryAdmin.contains(key);
    }

    public boolean superAdminOnly(String key) {
        return superAdminOnly.contains(key);
    }

    /** Whether administrators who give menu permissions may look at the menu ({@link AdminMenu#openToGranters()}). */
    public boolean openToGranters(String key) {
        return openToGranters.contains(key);
    }
}
