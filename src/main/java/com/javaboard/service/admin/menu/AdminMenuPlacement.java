package com.javaboard.service.admin.menu;

import com.javaboard.domain.menu.AdminMenuGroup;
import com.javaboard.domain.menu.AdminMenuPosition;
import com.javaboard.repository.menu.AdminMenuGroupRepository;
import com.javaboard.repository.menu.AdminMenuPositionRepository;
import com.javaboard.security.admin.AdminEntrances;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.common.GroupedLayout;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Where admin menus sit in the sidebar: the groups and their rules ({@link GroupedLayout}), and the place of a menu
 * that has none yet. Runs in the caller's transaction.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class AdminMenuPlacement {

    private final AdminMenuPositionRepository positions;
    private final AdminMenuGroupRepository groups;
    private final AdminMenuRegistry registry;
    private final AdminEntrances entrances;
    private final GroupedLayout<AdminMenuGroup, AdminMenuPosition> layout;

    public AdminMenuPlacement(AdminMenuPositionRepository positions, AdminMenuGroupRepository groups,
                              AdminMenuRegistry registry, AdminEntrances entrances) {
        this.positions = positions;
        this.groups = groups;
        this.registry = registry;
        this.entrances = entrances;
        this.layout = new GroupedLayout<>(groups, AdminMenuGroup::new, positions::findInGroup);
    }

    public GroupedLayout<AdminMenuGroup, AdminMenuPosition> layout() {
        return layout;
    }

    /**
     * Places every declared menu without a place, in starting order. A new site gets the starting groups, made in the
     * order of their first menu, and so do the menus of a module door ({@link AdminEntrances}) added later as a whole, and
     * those of a starting group none of whose menus was here before (a new kind of thing, e.g. AI). On a site already in
     * use a menu that names the one it belongs behind ({@link com.javaboard.security.menu.AdminMenu#after}) joins its
     * starting group where the site still has it. Any other menu that comes with an update goes last above the groups,
     * where the sidebar shows it under 미분류 ({@link AdminSidebar#visible}) until a super administrator puts it in a group.
     */
    public void placeMissing() {
        var placed = positions.findAllKeys();
        var doorsInUse = placed.stream().map(entrances::owner).collect(Collectors.toSet());
        var groupsInUse = registry.all().stream().filter(menu -> placed.contains(menu.key()))
                .map(AdminMenuRegistry.Menu::startingGroup).collect(Collectors.toSet());
        for (var menu : registry.all()) {
            if (placed.contains(menu.key())) {
                continue;
            }
            var position = positions.save(new AdminMenuPosition(menu.key()));
            boolean cameWithAnUpdate = doorsInUse.contains(entrances.owner(menu.key())) && groupsInUse.contains(menu.startingGroup());
            var kept = cameWithAnUpdate && !menu.after().isEmpty() ? groups.findByName(menu.startingGroup()) : Optional.<AdminMenuGroup>empty();
            if (kept.isPresent()) {
                layout.placeBehind(position, kept.get().getId(), menu.after());
            } else {
                layout.placeAtEnd(position, menu.startingGroup().isEmpty() || cameWithAnUpdate
                        ? null : layout.groupNamed(menu.startingGroup()).getId());
            }
        }
    }
}
