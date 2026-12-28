package com.javaboard.dto.admin;

import com.javaboard.security.menu.AdminMenuRegistry;

import java.util.List;
import java.util.function.Predicate;

/** One part of the admin sidebar: a group ({@code groupId} and {@code name} null = above every group) and its menus. */
public record AdminMenuSection(Long groupId, String name, List<AdminMenuRegistry.Menu> menus) {

    /** The same section with only the menus that pass. */
    public AdminMenuSection only(Predicate<AdminMenuRegistry.Menu> keep) {
        return new AdminMenuSection(groupId, name, menus.stream().filter(keep).toList());
    }

    /** Whether a folded sidebar shows this part's menus on the page of that menu: its own page, and always above the groups (new menus too). */
    public boolean opensAt(String active) {
        return groupId == null || menus.stream().anyMatch(menu -> menu.key().equals(active));
    }
}
