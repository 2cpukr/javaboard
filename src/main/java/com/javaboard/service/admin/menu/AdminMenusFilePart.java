package com.javaboard.service.admin.menu;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.menu.AdminMenuPosition;
import com.javaboard.dto.settings.SettingsFileComparison.Line;
import com.javaboard.repository.menu.AdminMenuPositionRepository;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.Arrangement;
import com.javaboard.service.settings.SettingsFilePart;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The groups of the admin sidebar, the places of the menus in them and which are hidden, in the settings file. The menus
 * always above the groups are not in it, nor what administrators may open.
 */
@Component
@Order(20)
class AdminMenusFilePart implements SettingsFilePart<AdminMenusFilePart.Content> {

    /** The arrangement and the hidden menus. */
    record Content(@NotNull @Valid Arrangement arrangement, @NotNull List<String> hidden) {
    }

    private final AdminMenuPositionRepository positions;
    private final AdminMenuPlacement placement;
    private final AdminMenuRegistry registry;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    AdminMenusFilePart(AdminMenuPositionRepository positions, AdminMenuPlacement placement, AdminMenuRegistry registry,
                       AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.positions = positions;
        this.placement = placement;
        this.registry = registry;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    @Override
    public String key() {
        return "adminMenus";
    }

    @Override
    public String title() {
        return "관리자 메뉴의 묶음 이름과 순서";
    }

    @Override
    public String note() {
        return "관리자마다 준 메뉴 권한은 담기지 않습니다.";
    }

    @Override
    public Class<Content> contentType() {
        return Content.class;
    }

    @Override
    public Content content() {
        var items = items();
        return new Content(placement.layout().arrangement(items),
                items.stream().filter(AdminMenuPosition::isHidden).map(AdminMenuPosition::getMenuKey).sorted().toList());
    }

    @Override
    public Proposal propose(Content uploaded, Upload upload) {
        var items = items();
        var wanted = placement.layout().rearrangement(uploaded.arrangement(), items, this::label);
        var lines = new ArrayList<Line>();
        wanted.changes().forEach(change -> lines.add(new Line(change.name(), change.now(), change.value())));
        // Only the menus the file names: one that came later keeps being shown or hidden.
        var named = uploaded.arrangement().keys();
        var turned = items.stream().filter(item -> named.contains(item.getMenuKey())
                && item.isHidden() != uploaded.hidden().contains(item.getMenuKey())).toList();
        turned.forEach(item -> lines.add(new Line(label(item.getMenuKey()), item.isHidden() ? "숨김" : "보임",
                item.isHidden() ? "보임" : "숨김")));
        return new Proposal(title() + " " + lines.size() + "곳", null, null, List.copyOf(lines), List.of(), () -> {
            placement.layout().arrange(wanted.target(), items);
            turned.forEach(item -> item.hide(!item.isHidden()));
            auditRecorder.recordAdminAction(AuditAction.ADMIN_MENU_ARRANGE, null);
            events.publishEvent(new AdminMenuLayoutChangedEvent());
        });
    }

    private String label(String key) {
        return registry.find(key).map(AdminMenuRegistry.Menu::label).orElse(key);
    }

    private List<AdminMenuPosition> items() {
        return positions.findAllByOrderBySortOrderAscMenuKeyAsc().stream()
                .filter(position -> registry.find(position.getMenuKey()).filter(menu -> !menu.startingGroup().isEmpty()).isPresent())
                .toList();
    }
}
