package com.javaboard.service.system;

import com.javaboard.domain.system.AdminAlert;
import com.javaboard.security.menu.AdminMenuAccess;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/** The page to open about an admin alert ({@link AdminAlertLists}), from every {@link AdminAlertLinkSource}. */
@Component
public class AdminAlertLinks {

    private final List<AdminAlertLink> links;
    private final AdminMenuAccess menus;

    public AdminAlertLinks(List<AdminAlertLinkSource> sources, AdminMenuAccess menus) {
        this.links = sources.stream().flatMap(source -> source.adminAlertLinks().stream())
                .sorted(Comparator.comparingInt((AdminAlertLink link) -> link.keyPrefix().length()).reversed())
                .toList();
        this.menus = menus;
    }

    /** For templates: {@code null} when no page is about it or the signed-in administrator may not open that page. */
    public AdminAlertLink of(AdminAlert alert) {
        return links.stream()
                .filter(link -> link.kind().equals(alert.getKind()) && alert.getAlertKey().startsWith(link.keyPrefix()))
                .findFirst()
                .filter(link -> menus.canRead(link.menu()))
                .map(link -> link.about(alert.getId()))
                .orElse(null);
    }
}
