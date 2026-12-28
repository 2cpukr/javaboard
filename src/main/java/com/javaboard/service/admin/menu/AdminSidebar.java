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
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The admin sidebar as arranged: the menus above every group, then each group with its menus, in order. Kept in
 * memory (read again after a change commits, and at least every {@link #TTL} for other servers). A declared menu
 * with no place yet is shown last above the groups, so a menu is never lost; places of menus no longer declared are
 * skipped. Menus that start above the groups (대시보드, 메뉴 관리) are always there, and hidden menus only {@link #sections}
 * lists. Templates use {@link #visible()}.
 */
@Component
public class AdminSidebar {

    static final String UNGROUPED = "미분류";
    static final Duration TTL = Duration.ofSeconds(30);
    /** This many menus and their group names fit a laptop's window without scrolling; a longer sidebar is folded. */
    static final int UNFOLDED = 15;
    /** The menus with a button in the header, in its order; the sidebar shows them only on phones, or when searched for. */
    private static final List<String> IN_HEADER = List.of("dashboard", "menus");

    private final AdminMenuGroupRepository groups;
    private final AdminMenuPositionRepository positions;
    private final AdminMenuRegistry registry;
    private final AdminMenuAccess access;
    private final AdminEntrances entrances;
    /** The arrangement: every section, and the keys of the menus hidden from the sidebar. */
    private record Arranged(List<AdminMenuSection> sections, Set<String> hidden) {
    }

    private final KeptValue<Arranged> kept = new KeptValue<>(TTL);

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
        return kept.get(this::load).sections();
    }

    /** The keys of the menus super administrators hid from the sidebar. */
    public Set<String> hidden() {
        return kept.get(this::load).hidden();
    }

    /**
     * The sections with the menus the signed-in administrator may open at the door this page was reached by
     * ({@link AdminEntrances}); hidden menus and empty groups are left out. Menus above the groups that belong in one (they came with an
     * update, or their group was deleted) are shown first of all under {@link #UNGROUPED}, so they are noticed.
     */
    public List<AdminMenuSection> visible() {
        var shown = new ArrayList<AdminMenuSection>();
        var hidden = hidden();
        for (var arranged : visibleAt(entrances.current())) {
            var section = arranged.only(menu -> !hidden.contains(menu.key()));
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

    /** Whether a sidebar of these sections is too long to show whole: then its groups are folded and menus can be searched. */
    public boolean folds(List<AdminMenuSection> sections) {
        return sections.stream().mapToInt(section -> section.menus().size()).sum() > UNFOLDED;
    }

    /** For the header: its menus the signed-in administrator may open at the door this page was reached by. */
    public List<AdminMenuRegistry.Menu> headerMenus() {
        return IN_HEADER.stream().filter(this::shows).flatMap(key -> registry.find(key).stream()).toList();
    }

    /** Whether the header has a button for this menu. */
    public boolean inHeader(AdminMenuRegistry.Menu menu) {
        return IN_HEADER.contains(menu.key());
    }

    /** For templates: whether the signed-in administrator may open this menu at the door this page was reached by. */
    public boolean shows(String menu) {
        return entrances.shows(entrances.current(), menu) && access.canRead(menu);
    }

    /** The arranged sections at a door: its own menus at a module door, the menus no door owns at {@code /admin} (hidden ones too). */
    public List<AdminMenuSection> visibleAt(Optional<AdminEntrance> door) {
        return sections().stream()
                .map(section -> section.only(menu -> entrances.shows(door, menu.key()) && access.canRead(menu.key())))
                .filter(section -> !section.menus().isEmpty()).toList();
    }

    /** After the change commits (or at once when published outside a transaction). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onChange(AdminMenuLayoutChangedEvent event) {
        kept.clear();
    }

    private Arranged load() {
        var top = new ArrayList<>(registry.all().stream().filter(menu -> menu.startingGroup().isEmpty()).toList());
        var placed = top.stream().map(AdminMenuRegistry.Menu::key).collect(Collectors.toCollection(HashSet::new));
        top.addAll(menusIn(null, placed));
        var sections = new ArrayList<AdminMenuSection>();
        for (var group : groups.findAllByOrderBySortOrderAscIdAsc()) {
            sections.add(new AdminMenuSection(group.getId(), group.getName(), menusIn(group.getId(), placed)));
        }
        registry.all().stream().filter(menu -> !placed.contains(menu.key())).forEach(top::add);
        sections.addFirst(new AdminMenuSection(null, null, List.copyOf(top)));
        return new Arranged(List.copyOf(sections), positions.findHiddenKeys());
    }

    private List<AdminMenuRegistry.Menu> menusIn(Long groupId, HashSet<String> placed) {
        return positions.findInGroup(groupId).stream()
                .map(position -> registry.find(position.getMenuKey()))
                .flatMap(Optional::stream)
                .filter(menu -> placed.add(menu.key()))
                .toList();
    }
}
