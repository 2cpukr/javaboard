package com.javaboard.service.admin.menu;

import com.javaboard.domain.menu.AdminMenuGroup;
import com.javaboard.domain.menu.AdminMenuPosition;
import com.javaboard.repository.menu.AdminMenuGroupRepository;
import com.javaboard.repository.menu.AdminMenuPositionRepository;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.common.GroupedLayout;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Where admin menus sit in the sidebar: the groups and their rules ({@link GroupedLayout}), and the place of a menu
 * that has none yet. Runs in the caller's transaction.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class AdminMenuPlacement {

    private final AdminMenuPositionRepository positions;
    private final AdminMenuRegistry registry;
    private final GroupedLayout<AdminMenuGroup, AdminMenuPosition> layout;

    public AdminMenuPlacement(AdminMenuPositionRepository positions, AdminMenuGroupRepository groups,
                              AdminMenuRegistry registry) {
        this.positions = positions;
        this.registry = registry;
        this.layout = new GroupedLayout<>(groups, AdminMenuGroup::new, positions::findInGroup);
    }

    public GroupedLayout<AdminMenuGroup, AdminMenuPosition> layout() {
        return layout;
    }

    /**
     * Places every declared menu without a place, in starting order: one with no starting group goes last above the
     * groups; the others go last in the group already holding the menus that start in the same group (super
     * administrators may have renamed it), else in the starting group by name, made when missing. On a new database
     * this makes the starting groups in the order of their first menu.
     */
    public void placeMissing() {
        var placed = positions.findAllKeys();
        for (var menu : registry.all()) {
            if (placed.contains(menu.key())) {
                continue;
            }
            var position = positions.save(new AdminMenuPosition(menu.key()));
            layout.placeAtEnd(position, menu.startingGroup().isEmpty() ? null : groupFor(menu));
        }
    }

    private Long groupFor(AdminMenuRegistry.Menu menu) {
        var siblings = registry.all().stream().filter(other -> !other.key().equals(menu.key())
                && other.startingGroup().equals(menu.startingGroup())).map(AdminMenuRegistry.Menu::key).toList();
        return positions.findAllById(siblings).stream().map(AdminMenuPosition::getGroupId).filter(Objects::nonNull)
                .findFirst().orElseGet(() -> layout.groupNamed(menu.startingGroup()).getId());
    }
}
