package com.javaboard.service.admin.menu;

import com.javaboard.security.admin.AdminAccess;
import com.javaboard.security.admin.AdminEntrance;
import com.javaboard.security.admin.AdminEntrances;
import com.javaboard.security.menu.AdminMenuRegistry;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The admin doors as the signed-in administrator sees them ({@link AdminEntrances}): the name and sign-in title of the
 * door a page was reached by, the header links to the other doors where they have menus, and the first menu of a door.
 */
@Component
public class AdminDoors {

    /** A header link to another door. */
    public record Link(String label, String href) {
    }

    static final String SITE_LABEL = "사이트 관리";

    private final AdminSidebar sidebar;
    private final AdminEntrances entrances;
    private final AdminAccess access;
    private final AdminMenuRegistry registry;

    public AdminDoors(AdminSidebar sidebar, AdminEntrances entrances, AdminAccess access, AdminMenuRegistry registry) {
        this.sidebar = sidebar;
        this.entrances = entrances;
        this.access = access;
        this.registry = registry;
    }

    /** The module door of this request; empty at {@code /admin}. */
    public Optional<AdminEntrance> current() {
        return entrances.current();
    }

    /** The header name of the door ({@code 쇼핑몰 관리}), or null at {@code /admin}. */
    public String label() {
        return current().map(AdminEntrance::label).orElse(null);
    }

    /** The sign-in page's heading. */
    public String signInTitle() {
        return current().map(door -> door.label() + "자 로그인").orElse("관리자 로그인");
    }

    /** Links to the other doors where this administrator may open a menu of their own. */
    public List<Link> switches() {
        var door = current();
        var links = new ArrayList<Link>();
        if (door.isPresent() && menus(Optional.empty()).stream().anyMatch(key -> !registry.openToEveryAdmin(key))) {
            links.add(new Link(SITE_LABEL, address("/admin/dashboard")));
        }
        for (var other : entrances.all()) {
            if (!door.equals(Optional.of(other)) && !menus(Optional.of(other)).isEmpty()) {
                links.add(new Link(other.label(), address("/" + other.path() + "/")));
            }
        }
        return links;
    }

    /** The first menu this administrator may open at a door, in sidebar order, leaving out menus open to everyone. */
    public Optional<String> firstMenu(Optional<AdminEntrance> door) {
        return menus(door).stream().filter(key -> !registry.openToEveryAdmin(key)).findFirst();
    }

    private List<String> menus(Optional<AdminEntrance> door) {
        return sidebar.visibleAt(door).stream().flatMap(section -> section.menus().stream())
                .map(AdminMenuRegistry.Menu::key).toList();
    }

    /** {@code path} under the context path and the secret admin path, as no door rewrites it. */
    private String address(String path) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return path;
        }
        var request = attributes.getRequest();
        var context = request.getContextPath();
        return entrances.address(access, context + path, context, request.getServerName(), Optional.empty());
    }
}
