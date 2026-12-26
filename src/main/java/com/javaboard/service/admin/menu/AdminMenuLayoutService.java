package com.javaboard.service.admin.menu;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.menu.AdminMenuPosition;
import com.javaboard.dto.common.GroupRequest;
import com.javaboard.dto.common.PlaceRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.menu.AdminMenuPositionRepository;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.GroupedLayoutOperations;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * How super administrators arrange the admin sidebar: groups they make, name, order and delete, and where each menu
 * sits, by the rules of {@link com.javaboard.service.common.GroupedLayout}, which menus the sidebar leaves out, and back
 * to the arrangement of a new site. Menus that start above the groups (대시보드, 메뉴 관리) always stay there. Deleting a
 * group puts its menus last above the groups. Every change is audited and announced ({@link AdminMenuLayoutChangedEvent}); a move that is not possible
 * changes and records nothing.
 */
@Service
public class AdminMenuLayoutService implements GroupedLayoutOperations {

    private final AdminMenuPositionRepository positions;
    private final AdminMenuPlacement placement;
    private final AdminMenuRegistry registry;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public AdminMenuLayoutService(AdminMenuPositionRepository positions, AdminMenuPlacement placement,
                                  AdminMenuRegistry registry, AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.positions = positions;
        this.placement = placement;
        this.registry = registry;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** Moves the menu; a hidden one is shown again. */
    @Override
    @Transactional
    public void place(String key, PlaceRequest request) {
        var position = movable(key);
        boolean shown = position.hide(false);
        if (placement.layout().place(position, request) || shown) {
            changed(AuditAction.ADMIN_MENU_PLACE, key);
        }
    }

    /** Leaves the menu out of the sidebar, or shows it again where it was. Its page still opens and permissions stay. */
    @Transactional
    public void hide(String key, boolean hidden) {
        if (movable(key).hide(hidden)) {
            auditRecorder.recordAdminAction(AuditAction.ADMIN_MENU_HIDE, key, "hidden=" + hidden);
            events.publishEvent(new AdminMenuLayoutChangedEvent());
        }
    }

    /** Puts every group and menu back as on a new site: added groups go, renamed ones return, nothing is hidden. */
    @Transactional
    public void reset() {
        positions.deleteAllInBatch();
        placement.layout().deleteAllGroups();
        placement.placeMissing();
        changed(AuditAction.ADMIN_MENU_RESET, null);
    }

    private AdminMenuPosition movable(String key) {
        var menu = registry.find(key).orElseThrow(AdminMenuLayoutService::notFound);
        if (menu.startingGroup().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "'" + menu.label() + "' 메뉴는 늘 맨 위에 있어 옮기거나 숨길 수 없습니다.");
        }
        return positions.findById(key).orElseThrow(AdminMenuLayoutService::notFound);
    }

    private static BusinessException notFound() {
        return new BusinessException(HttpStatus.NOT_FOUND, "메뉴를 찾을 수 없습니다.");
    }

    @Override
    @Transactional
    public Long createGroup(GroupRequest request) {
        var group = placement.layout().createGroup(request);
        changed(AuditAction.ADMIN_MENU_GROUP_CREATE, String.valueOf(group.getId()));
        return group.getId();
    }

    @Override
    @Transactional
    public void updateGroup(Long id, GroupRequest request) {
        var layout = placement.layout();
        if (layout.updateGroup(layout.group(id), request)) {
            changed(AuditAction.ADMIN_MENU_GROUP_UPDATE, String.valueOf(id));
        }
    }

    /** Deletes the group; its menus go last above the groups, in their order. */
    @Override
    @Transactional
    public void deleteGroup(Long id) {
        var layout = placement.layout();
        layout.deleteGroup(layout.group(id));
        changed(AuditAction.ADMIN_MENU_GROUP_DELETE, String.valueOf(id));
    }

    private void changed(AuditAction action, String targetId) {
        auditRecorder.recordAdminAction(action, targetId);
        events.publishEvent(new AdminMenuLayoutChangedEvent());
    }
}
