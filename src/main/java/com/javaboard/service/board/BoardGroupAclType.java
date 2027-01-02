package com.javaboard.service.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.service.acl.AclResourceEntry;
import com.javaboard.service.acl.AclResourceType;
import org.springframework.stereotype.Component;

import java.util.List;

/** Permissions on a group of boards ({@code BOARD_GROUP} + id), which its boards follow while they have none. */
@Component
class BoardGroupAclType implements AclResourceType {

    private final BoardGroupRepository groups;

    BoardGroupAclType(BoardGroupRepository groups) {
        this.groups = groups;
    }

    @Override
    public String type() {
        return BoardAcl.GROUP;
    }

    @Override
    public String label() {
        return "게시판 그룹";
    }

    @Override
    public List<AclResourceEntry> entries() {
        return groups.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(group -> new AclResourceEntry(String.valueOf(group.getId()), group.getName(), null,
                        group.isActive())).toList();
    }

    @Override
    public String adminMenu() {
        return BoardGroupAdminService.MENU;
    }

    @Override
    public List<AclPermission> permissions() {
        return BoardAcl.PERMISSIONS;
    }

    @Override
    public boolean exists(String key) {
        return BoardAcl.id(key).map(groups::existsById).orElse(false);
    }
}
