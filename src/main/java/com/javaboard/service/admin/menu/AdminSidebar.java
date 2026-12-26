package com.javaboard.service.admin.menu;

import com.javaboard.dto.admin.AdminMenuSection;
import com.javaboard.repository.menu.AdminMenuGroupRepository;
import com.javaboard.repository.menu.AdminMenuPositionRepository;
import com.javaboard.security.admin.AdminEntrance;
import com.javaboard.security.admin.AdminEntrances;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.common.KeptValue;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/**
 * The admin sidebar as arranged: the menus above every group, then each group with its menus, in order. Kept in
 * memory (read again after a change commits, and at least every {@link #TTL} for other servers). A declared menu
 * with no place yet is shown last above the groups, so a menu is never lost; places of menus no longer declared are
 * skipped. Templates use {@link #visible()}.
 */
@Component
public class AdminSidebar {

    static final String UNGROUPED = "미분류";
    static final Duration TTL = Duration.ofSeconds(30);

    private final AdminMenuGroupRepository groups;
    private final AdminMenuPositionRepository positions;
    private final AdminMenuRegistry registry;
    private final AdminMenuAccess access;
    private final AdminEntrances entrances;
    private final KeptValue<List<AdminMenuSection>> kept = new KeptValue<>(TTL);

    public AdminSidebar(AdminMenuGroupRepository groups, AdminMenuPositionRepository positions,
                        AdminMenuRegistry registry, AdminMenuAccess access, AdminEntrances entrances) {
        this.groups = groups;
        this.positions = positions;
        this.registry = registry;
        this.access = access;
        this.entrances = entrances;
    }

    /** Every section with every menu; the first is the one above the groups (it may be empty). */
    public List<AdminMenuSection> sections() {
        return kept.get(this::load);
    }

    /**
     * The sections with the menus the signed-in administrator may open at the door this page was reached by
     * ({@link AdminEntrances}); empty groups are left out. Menus above the groups that belong in one (they came with an
     * update, or their group was deleted) are shown first of all under {@link #UNGROUPED}, so they are noticed.
     */
    public List<AdminMenuSection> visible() {
        var shown = new ArrayList<AdminMenuSection>();
        for (var section : visibleAt(entrances.current())) {
            if (section.groupId() == null) {
                shown.add(new AdminMenuSection(null, UNGROUPED, section.menus()).only(menu -> !menu.startingGroup().isEmpty()));
                shown.add(section.only(menu -> menu.startingGroup().isEmpty()));
            } else {
                shown.add(section);
            }
        }
        shown.removeIf(section -> section.menus().isEmpty());
        return List.copyOf(shown);
    }

    /** The arranged sections at a door: its own menus at a module door, the menus no door owns at {@code /admin}. */
    public List<AdminMenuSection> visibleAt(Optional<AdminEntrance> door) {
        return sections().stream()
                .map(section -> section.only(menu -> entrances.shows(door, menu.key()) && access.canRead(menu.key())))
                .filter(section -> !section.menus().isEmpty()).toList();
    }

    /** The sections with the menus granted per administrator (for permission settings); empty groups are left out. */
    public List<AdminMenuSection> grantable() {
        return sections().stream().map(section -> section.only(menu -> registry.isGrantable(menu.key())))
                .filter(section -> !section.menus().isEmpty()).toList();
    }

    /** After the change commits (or at once when published outside a transaction). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onChange(AdminMenuLayoutChangedEvent event) {
        kept.clear();
    }

    private List<AdminMenuSection> load() {
        var placed = new HashSet<String>();
        var top = new ArrayList<>(menusIn(null, placed));
        var sections = new ArrayList<AdminMenuSection>();
        for (var group : groups.findAllByOrderBySortOrderAscIdAsc()) {
            sections.add(new AdminMenuSection(group.getId(), group.getName(), menusIn(group.getId(), placed)));
        }
        registry.all().stream().filter(menu -> !placed.contains(menu.key())).forEach(top::add);
        sections.addFirst(new AdminMenuSection(null, null, List.copyOf(top)));
        return List.copyOf(sections);
    }

    private List<AdminMenuRegistry.Menu> menusIn(Long groupId, HashSet<String> placed) {
        return positions.findInGroup(groupId).stream()
                .map(position -> registry.find(position.getMenuKey()))
                .flatMap(Optional::stream)
                .peek(menu -> placed.add(menu.key()))
                .toList();
    }
}
