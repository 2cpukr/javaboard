package com.javaboard.service.admin.menu;

import com.javaboard.domain.menu.AdminMenuPin;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.menu.AdminMenuGroupRepository;
import com.javaboard.repository.menu.AdminMenuPinRepository;
import com.javaboard.security.DatabaseUserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * The sidebar groups each administrator keeps open (the pin beside a group's name). Only how their own menu looks: it
 * gives no permission and is not audited. Pins go with the group or the administrator (foreign keys).
 */
@Service
public class AdminMenuPins {

    private final AdminMenuPinRepository pins;
    private final AdminMenuGroupRepository groups;

    public AdminMenuPins(AdminMenuPinRepository pins, AdminMenuGroupRepository groups) {
        this.pins = pins;
        this.groups = groups;
    }

    /** For the layout: the groups the signed-in administrator keeps open. */
    @Transactional(readOnly = true)
    public Set<Long> mine() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() != null ? pins.findGroupIds(principal.getAdminUserId()) : Set.of();
    }

    /** Keeps the group open for the administrator, or no longer; the same again changes nothing. */
    @Transactional
    public void pin(Long adminUserId, Long groupId, boolean pinned) {
        if (!pinned) {
            pins.unpin(adminUserId, groupId);
            return;
        }
        if (!groups.existsById(groupId)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "없는 메뉴 그룹입니다. 화면을 새로 고쳐 주세요.");
        }
        if (!pins.existsByAdminUserIdAndGroupId(adminUserId, groupId)) {
            pins.save(new AdminMenuPin(adminUserId, groupId));
        }
    }
}
